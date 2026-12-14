package com.food.order.service;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.common.events.Topics;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ForbiddenException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.messaging.OutboxService;
import com.food.common.web.CurrentUser;
import com.food.common.web.PageResult;
import com.food.common.web.Roles;
import com.food.order.client.RestaurantGateway;
import com.food.order.dto.CreateOrderRequest;
import com.food.order.dto.OrderResponse;
import com.food.order.entity.CustomerOrder;
import com.food.order.entity.OrderItem;
import com.food.order.entity.OrderStatus;
import com.food.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * Order side of the Saga (choreography, no central coordinator):
 *   ORDER_CREATED  -> payment-service lets the customer pay
 *   PAYMENT_SUCCEEDED -> order CONFIRMED          PAYMENT_FAILED -> order CANCELLED (compensation)
 *   unpaid too long / customer cancels -> ORDER_CANCELLED -> payment-service closes or refunds the payment
 * Every state change and its event are written in ONE transaction (transactional outbox).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final Map<OrderStatus, OrderStatus> NEXT = Map.of(
            OrderStatus.CONFIRMED, OrderStatus.PREPARING,
            OrderStatus.PREPARING, OrderStatus.OUT_FOR_DELIVERY,
            OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED);

    private final OrderRepository orderRepository;
    private final RestaurantGateway restaurantGateway;
    private final OutboxService outbox;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.order.payment-timeout-minutes:5}")
    private long paymentTimeoutMinutes;

    // ---------------- create ----------------

    /**
     * Not @Transactional on purpose: the (possibly slow) call to restaurant-service must not hold a database
     * connection. Only the save plus the outbox event run inside a transaction.
     */
    public OrderResponse create(CurrentUser user, CreateOrderRequest req) {
        QuoteResponse quote = restaurantGateway.quote(req.restaurantId(), new QuoteRequest(
                req.items().stream().map(l -> new QuoteRequest.Line(l.menuItemId(), l.quantity())).toList()));

        CustomerOrder saved = transactionTemplate.execute(status -> {
            CustomerOrder order = new CustomerOrder();
            order.setUserId(user.id());
            order.setUserEmail(user.email());
            order.setRestaurantId(quote.restaurantId());
            order.setRestaurantName(quote.restaurantName());
            order.setRestaurantOwnerId(quote.ownerId());
            order.setStatus(OrderStatus.PENDING_PAYMENT);
            order.setDeliveryAddress(req.deliveryAddress());
            order.setPaymentDeadline(Instant.now().plus(paymentTimeoutMinutes, ChronoUnit.MINUTES));

            BigDecimal total = BigDecimal.ZERO;
            for (QuoteResponse.Item q : quote.items()) {
                OrderItem item = new OrderItem();
                item.setOrder(order);
                item.setMenuItemId(q.menuItemId());
                item.setItemName(q.name());
                item.setUnitPrice(q.unitPrice());
                item.setQuantity(q.quantity());
                order.getItems().add(item);
                total = total.add(q.unitPrice().multiply(BigDecimal.valueOf(q.quantity())));
            }
            order.setTotalAmount(total);
            orderRepository.save(order);
            publish(OrderEvent.CREATED, order, null, false);
            return order;
        });
        return OrderResponse.from(saved);
    }

    // ---------------- saga: reacting to payment events ----------------

    /** Safe to receive twice (Kafka is at-least-once): every branch checks the current status first. */
    @Transactional
    public void handlePaymentEvent(PaymentEvent event) {
        CustomerOrder order = orderRepository.findByIdForUpdate(event.orderId()).orElse(null);
        if (order == null) {
            log.warn("Payment event {} for unknown order {}", event.type(), event.orderId());
            return;
        }
        switch (event.type()) {
            case PaymentEvent.SUCCEEDED -> {
                if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                    order.setStatus(OrderStatus.CONFIRMED);
                    order.setUpdatedAt(Instant.now());
                    publish(OrderEvent.CONFIRMED, order, null, false);
                } else if (order.getStatus() == OrderStatus.CANCELLED) {
                    // paid just after we cancelled (timeout race): compensate by asking for a refund
                    publish(OrderEvent.CANCELLED, order, "PAID_AFTER_CANCEL", true);
                }
            }
            case PaymentEvent.FAILED -> {
                if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                    cancelInternal(order, "PAYMENT_FAILED", false);
                }
            }
            default -> log.debug("Ignoring payment event {}", event.type());
        }
    }

    // ---------------- cancel / expire ----------------

    @Transactional
    public OrderResponse cancel(CurrentUser user, Long orderId) {
        CustomerOrder order = lock(orderId);
        assertCustomerOrAdmin(user, order);
        switch (order.getStatus()) {
            case PENDING_PAYMENT -> cancelInternal(order, "USER_CANCELLED", false);
            case CONFIRMED -> cancelInternal(order, "USER_CANCELLED", true); // paid: ask payment-service to refund
            default -> throw new BadRequestException(
                    "This order can no longer be cancelled (status: " + order.getStatus() + ")");
        }
        return OrderResponse.from(order);
    }

    /** Called by the scheduler for orders whose payment window has passed. */
    @Transactional
    public boolean expireIfUnpaid(Long orderId) {
        CustomerOrder order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PENDING_PAYMENT
                || order.getPaymentDeadline().isAfter(Instant.now())) {
            return false; // paid or already handled in the meantime
        }
        cancelInternal(order, "PAYMENT_TIMEOUT", false);
        return true;
    }

    // ---------------- restaurant side ----------------

    @Transactional
    public OrderResponse advance(CurrentUser user, Long orderId, OrderStatus target) {
        user.requireRole(Roles.RESTAURANT_OWNER, Roles.ADMIN);
        CustomerOrder order = lock(orderId);
        if (!user.isAdmin() && !order.getRestaurantOwnerId().equals(user.id())) {
            throw new ForbiddenException("This order belongs to another restaurant");
        }
        if (NEXT.get(order.getStatus()) != target) {
            throw new BadRequestException("Invalid status change " + order.getStatus() + " -> " + target);
        }
        order.setStatus(target);
        order.setUpdatedAt(Instant.now());
        publish(OrderEvent.STATUS_CHANGED, order, null, false);
        return OrderResponse.from(order);
    }

    // ---------------- queries ----------------

    @Transactional(readOnly = true)
    public PageResult<OrderResponse> mine(CurrentUser user, int page, int size) {
        return PageResult.from(orderRepository.findByUserId(user.id(), pageable(page, size)), OrderResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResult<OrderResponse> forRestaurantOwner(CurrentUser user, int page, int size) {
        user.requireRole(Roles.RESTAURANT_OWNER, Roles.ADMIN);
        var result = user.isAdmin()
                ? orderRepository.findAll(pageable(page, size))
                : orderRepository.findByRestaurantOwnerId(user.id(), pageable(page, size));
        return PageResult.from(result, OrderResponse::from);
    }

    @Transactional(readOnly = true)
    public OrderResponse get(CurrentUser user, Long orderId) {
        CustomerOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        boolean allowed = user.isAdmin() || order.getUserId().equals(user.id())
                || order.getRestaurantOwnerId().equals(user.id());
        if (!allowed) {
            throw new ResourceNotFoundException("Order not found: " + orderId); // do not reveal it exists
        }
        return OrderResponse.from(order);
    }

    // ---------------- helpers ----------------

    private void cancelInternal(CustomerOrder order, String reason, boolean refundRequired) {
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelReason(reason);
        order.setUpdatedAt(Instant.now());
        publish(OrderEvent.CANCELLED, order, reason, refundRequired);
    }

    private void publish(String type, CustomerOrder order, String reason, boolean refundRequired) {
        outbox.publish(Topics.ORDER_EVENTS, String.valueOf(order.getId()),
                OrderEvent.of(type, order.getId(), order.getUserId(), order.getUserEmail(), order.getTotalAmount(),
                        order.getRestaurantName(), order.getStatus().name(), reason, refundRequired));
    }

    private CustomerOrder lock(Long orderId) {
        return orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
    }

    private void assertCustomerOrAdmin(CurrentUser user, CustomerOrder order) {
        if (!user.isAdmin() && !order.getUserId().equals(user.id())) {
            throw new ResourceNotFoundException("Order not found: " + order.getId());
        }
    }

    private PageRequest pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
