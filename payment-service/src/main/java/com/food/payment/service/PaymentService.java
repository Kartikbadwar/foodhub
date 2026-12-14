package com.food.payment.service;

import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.common.events.Topics;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.messaging.OutboxService;
import com.food.common.web.CurrentUser;
import com.food.payment.dto.PaymentRequest;
import com.food.payment.dto.PaymentResponse;
import com.food.payment.entity.Payable;
import com.food.payment.entity.PayableStatus;
import com.food.payment.entity.Payment;
import com.food.payment.entity.PaymentStatus;
import com.food.payment.repository.PayableRepository;
import com.food.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Payment side of the Saga. Simulated gateway: no real money moves. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PayableRepository payableRepository;
    private final PaymentRepository paymentRepository;
    private final OutboxService outbox;

    /**
     * The payable row is locked (SELECT ... FOR UPDATE), so a payment cannot race with a cancellation of the
     * same order, and the idempotency key makes client retries safe.
     */
    @Transactional
    public PaymentResponse pay(CurrentUser user, PaymentRequest req) {
        Payable payable = payableRepository.findByIdForUpdate(req.orderId())
                .filter(p -> p.getUserId().equals(user.id()))
                .orElseThrow(() -> new ResourceNotFoundException("Order not found, or not ready for payment yet"));

        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(req.idempotencyKey());
        if (existing.isPresent()) {
            if (!existing.get().getOrderId().equals(req.orderId())) {
                throw new ConflictException("Idempotency key already used for another order");
            }
            return PaymentResponse.from(existing.get()); // a retry: return the original result, never charge twice
        }
        if (payable.getStatus() != PayableStatus.OPEN) {
            throw new BadRequestException("This order can no longer be paid (status: " + payable.getStatus() + ")");
        }

        boolean declined = Boolean.TRUE.equals(req.simulateFailure());
        Payment payment = new Payment();
        payment.setOrderId(payable.getOrderId());
        payment.setAmount(payable.getAmount());
        payment.setMethod(req.method());
        payment.setIdempotencyKey(req.idempotencyKey());
        payment.setStatus(declined ? PaymentStatus.FAILED : PaymentStatus.SUCCESS);
        payment.setTransactionId(declined ? null : "TXN-" + UUID.randomUUID());
        paymentRepository.save(payment);

        payable.setUpdatedAt(Instant.now());
        if (declined) {
            payable.setStatus(PayableStatus.CANCELLED); // order-service will cancel the order (compensation)
            publish(PaymentEvent.FAILED, payable, null, "DECLINED");
        } else {
            payable.setStatus(PayableStatus.PAID);
            publish(PaymentEvent.SUCCEEDED, payable, payment.getTransactionId(), null);
        }
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> forOrder(CurrentUser user, Long orderId) {
        Payable payable = payableRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
        if (!user.isAdmin() && !payable.getUserId().equals(user.id())) {
            throw new ResourceNotFoundException("Order not found: " + orderId);
        }
        return paymentRepository.findByOrderIdOrderByIdDesc(orderId).stream().map(PaymentResponse::from).toList();
    }

    /** Reacts to order events. Safe to receive twice: each branch checks the current status first. */
    @Transactional
    public void handleOrderEvent(OrderEvent event) {
        switch (event.type()) {
            case OrderEvent.CREATED -> {
                if (!payableRepository.existsById(event.orderId())) {
                    Payable payable = new Payable();
                    payable.setOrderId(event.orderId());
                    payable.setUserId(event.userId());
                    payable.setUserEmail(event.userEmail());
                    payable.setAmount(event.amount());
                    payableRepository.save(payable);
                }
            }
            case OrderEvent.CANCELLED -> payableRepository.findByIdForUpdate(event.orderId()).ifPresentOrElse(
                    payable -> onOrderCancelled(payable, event),
                    () -> log.warn("Cancellation for unknown order {}", event.orderId()));
            default -> log.debug("Ignoring order event {}", event.type());
        }
    }

    private void onOrderCancelled(Payable payable, OrderEvent event) {
        if (payable.getStatus() == PayableStatus.OPEN) {
            payable.setStatus(PayableStatus.CANCELLED); // nobody can pay for it any more
            payable.setUpdatedAt(Instant.now());
        } else if (payable.getStatus() == PayableStatus.PAID && event.refundRequired()) {
            paymentRepository.findByOrderIdAndStatus(payable.getOrderId(), PaymentStatus.SUCCESS)
                    .forEach(p -> p.setStatus(PaymentStatus.REFUNDED)); // simulated refund
            payable.setStatus(PayableStatus.REFUNDED);
            payable.setUpdatedAt(Instant.now());
            publish(PaymentEvent.REFUNDED, payable, null, event.reason());
        }
        // CANCELLED / REFUNDED: already handled (duplicate event)
    }

    private void publish(String type, Payable payable, String transactionId, String reason) {
        outbox.publish(Topics.PAYMENT_EVENTS, String.valueOf(payable.getOrderId()),
                PaymentEvent.of(type, payable.getOrderId(), payable.getUserId(), payable.getUserEmail(),
                        payable.getAmount(), transactionId, reason));
    }
}
