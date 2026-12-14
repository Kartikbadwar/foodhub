package com.food.order;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.common.events.Topics;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ForbiddenException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.exception.ServiceUnavailableException;
import com.food.common.messaging.OutboxService;
import com.food.common.web.CurrentUser;
import com.food.order.client.RestaurantGateway;
import com.food.order.dto.CreateOrderRequest;
import com.food.order.dto.OrderResponse;
import com.food.order.entity.CustomerOrder;
import com.food.order.entity.OrderStatus;
import com.food.order.repository.OrderRepository;
import com.food.order.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class OrderServiceTest {

    private final OrderRepository orders = mock(OrderRepository.class);
    private final RestaurantGateway restaurants = mock(RestaurantGateway.class);
    private final OutboxService outbox = mock(OutboxService.class);
    private OrderService service;

    private final CurrentUser customer = new CurrentUser(5L, "asha@x.com", "CUSTOMER");
    private final CurrentUser owner = new CurrentUser(9L, "owner@x.com", "RESTAURANT_OWNER");

    @BeforeEach
    void setUp() {
        // a TransactionTemplate over a mock transaction manager simply runs the callback
        service = new OrderService(orders, restaurants, outbox, new TransactionTemplate(mock(PlatformTransactionManager.class)));
        ReflectionTestUtils.setField(service, "paymentTimeoutMinutes", 5L);
        when(orders.save(any(CustomerOrder.class))).thenAnswer(i -> {
            CustomerOrder o = i.getArgument(0);
            o.setId(100L);
            return o;
        });
    }

    private CustomerOrder order(OrderStatus status) {
        CustomerOrder o = new CustomerOrder();
        o.setId(100L);
        o.setUserId(5L);
        o.setUserEmail("asha@x.com");
        o.setRestaurantId(7L);
        o.setRestaurantName("Spice Garden");
        o.setRestaurantOwnerId(9L);
        o.setStatus(status);
        o.setTotalAmount(new BigDecimal("310.00"));
        o.setDeliveryAddress("12 MG Road");
        o.setPaymentDeadline(Instant.now().plusSeconds(300));
        when(orders.findByIdForUpdate(100L)).thenReturn(Optional.of(o));
        when(orders.findById(100L)).thenReturn(Optional.of(o));
        return o;
    }

    private OrderEvent publishedEvent() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(outbox).publish(eq(Topics.ORDER_EVENTS), eq("100"), captor.capture());
        return (OrderEvent) captor.getValue();
    }

    private PaymentEvent payment(String type) {
        return PaymentEvent.of(type, 100L, 5L, "asha@x.com", new BigDecimal("310.00"), "TXN-1", null);
    }

    // ---------- create ----------

    @Test
    void createStoresTheOrderWithQuotedPricesAndPublishesOrderCreated() {
        when(restaurants.quote(eq(7L), any(QuoteRequest.class))).thenReturn(new QuoteResponse(7L, "Spice Garden", 9L, List.of(
                new QuoteResponse.Item(1L, "Naan", new BigDecimal("45.00"), 2),
                new QuoteResponse.Item(2L, "Dal", new BigDecimal("220.00"), 1))));

        OrderResponse res = service.create(customer, new CreateOrderRequest(7L,
                List.of(new CreateOrderRequest.Line(1L, 2), new CreateOrderRequest.Line(2L, 1)), "12 MG Road"));

        assertEquals(OrderStatus.PENDING_PAYMENT, res.status());
        assertEquals(0, new BigDecimal("310.00").compareTo(res.totalAmount()));
        assertEquals(2, res.items().size());
        assertTrue(res.paymentDeadline().isAfter(Instant.now()));
        OrderEvent event = publishedEvent();
        assertEquals(OrderEvent.CREATED, event.type());
        assertEquals(5L, event.userId());
        assertEquals(0, new BigDecimal("310.00").compareTo(event.amount()));
    }

    @Test
    void createFailsCleanlyWhenRestaurantServiceIsDown() {
        when(restaurants.quote(any(), any())).thenThrow(new ServiceUnavailableException("down"));

        assertThrows(ServiceUnavailableException.class, () -> service.create(customer,
                new CreateOrderRequest(7L, List.of(new CreateOrderRequest.Line(1L, 1)), "addr")));

        verify(orders, never()).save(any());
        verifyNoInteractions(outbox);
    }

    // ---------- saga: payment events ----------

    @Test
    void paymentSucceededConfirmsTheOrder() {
        CustomerOrder o = order(OrderStatus.PENDING_PAYMENT);
        service.handlePaymentEvent(payment(PaymentEvent.SUCCEEDED));
        assertEquals(OrderStatus.CONFIRMED, o.getStatus());
        assertEquals(OrderEvent.CONFIRMED, publishedEvent().type());
    }

    @Test
    void aDuplicatePaymentSucceededEventIsIgnored() {
        order(OrderStatus.CONFIRMED);
        service.handlePaymentEvent(payment(PaymentEvent.SUCCEEDED));
        verifyNoInteractions(outbox);
    }

    @Test
    void paymentFailedCancelsTheOrder() {
        CustomerOrder o = order(OrderStatus.PENDING_PAYMENT);
        service.handlePaymentEvent(payment(PaymentEvent.FAILED));
        assertEquals(OrderStatus.CANCELLED, o.getStatus());
        assertEquals("PAYMENT_FAILED", o.getCancelReason());
        OrderEvent event = publishedEvent();
        assertEquals(OrderEvent.CANCELLED, event.type());
        assertFalse(event.refundRequired());
    }

    @Test
    void paymentArrivingAfterCancellationRequestsARefund() {
        CustomerOrder o = order(OrderStatus.CANCELLED);
        service.handlePaymentEvent(payment(PaymentEvent.SUCCEEDED));
        assertEquals(OrderStatus.CANCELLED, o.getStatus()); // stays cancelled
        OrderEvent event = publishedEvent();
        assertEquals(OrderEvent.CANCELLED, event.type());
        assertTrue(event.refundRequired());
        assertEquals("PAID_AFTER_CANCEL", event.reason());
    }

    @Test
    void paymentEventForUnknownOrderIsIgnored() {
        when(orders.findByIdForUpdate(100L)).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> service.handlePaymentEvent(payment(PaymentEvent.SUCCEEDED)));
        verifyNoInteractions(outbox);
    }

    // ---------- cancel / expire ----------

    @Test
    void customerCancelsAnUnpaidOrderWithoutRefund() {
        CustomerOrder o = order(OrderStatus.PENDING_PAYMENT);
        assertEquals(OrderStatus.CANCELLED, service.cancel(customer, 100L).status());
        assertEquals("USER_CANCELLED", o.getCancelReason());
        assertFalse(publishedEvent().refundRequired());
    }

    @Test
    void cancellingAPaidOrderRequestsARefund() {
        order(OrderStatus.CONFIRMED);
        service.cancel(customer, 100L);
        assertTrue(publishedEvent().refundRequired());
    }

    @Test
    void anOrderBeingPreparedCannotBeCancelled() {
        order(OrderStatus.PREPARING);
        assertThrows(BadRequestException.class, () -> service.cancel(customer, 100L));
        verifyNoInteractions(outbox);
    }

    @Test
    void youCannotCancelSomeoneElsesOrder() {
        order(OrderStatus.PENDING_PAYMENT);
        assertThrows(ResourceNotFoundException.class, () -> service.cancel(new CurrentUser(77L, "x@x.com", "CUSTOMER"), 100L));
    }

    @Test
    void unpaidOrderPastItsDeadlineIsCancelled() {
        CustomerOrder o = order(OrderStatus.PENDING_PAYMENT);
        o.setPaymentDeadline(Instant.now().minusSeconds(10));
        assertTrue(service.expireIfUnpaid(100L));
        assertEquals("PAYMENT_TIMEOUT", o.getCancelReason());
        assertEquals(OrderEvent.CANCELLED, publishedEvent().type());
    }

    @Test
    void paidOrdersAreNeverExpired() {
        CustomerOrder o = order(OrderStatus.CONFIRMED);
        o.setPaymentDeadline(Instant.now().minusSeconds(10));
        assertFalse(service.expireIfUnpaid(100L));
        verifyNoInteractions(outbox);
    }

    // ---------- restaurant side ----------

    @Test
    void ownerMovesTheOrderThroughTheKitchenSteps() {
        CustomerOrder o = order(OrderStatus.CONFIRMED);
        assertEquals(OrderStatus.PREPARING, service.advance(owner, 100L, OrderStatus.PREPARING).status());
        assertEquals(OrderEvent.STATUS_CHANGED, publishedEvent().type());
        assertEquals(OrderStatus.PREPARING, o.getStatus());
    }

    @Test
    void statusCannotSkipSteps() {
        order(OrderStatus.CONFIRMED);
        assertThrows(BadRequestException.class, () -> service.advance(owner, 100L, OrderStatus.DELIVERED));
    }

    @Test
    void anotherRestaurantOwnerCannotChangeTheOrder() {
        order(OrderStatus.CONFIRMED);
        assertThrows(ForbiddenException.class,
                () -> service.advance(new CurrentUser(77L, "other@x.com", "RESTAURANT_OWNER"), 100L, OrderStatus.PREPARING));
    }

    @Test
    void customersCannotAdvanceOrders() {
        assertThrows(ForbiddenException.class, () -> service.advance(customer, 100L, OrderStatus.PREPARING));
    }

    @Test
    void adminCanAdvanceAnyOrder() {
        order(OrderStatus.CONFIRMED);
        assertEquals(OrderStatus.PREPARING,
                service.advance(new CurrentUser(1L, "admin@x.com", "ADMIN"), 100L, OrderStatus.PREPARING).status());
    }

    // ---------- reading ----------

    @Test
    void strangersCannotSeeAnOrderButItsCustomerAndRestaurantCan() {
        order(OrderStatus.CONFIRMED);
        assertThrows(ResourceNotFoundException.class, () -> service.get(new CurrentUser(77L, "x@x.com", "CUSTOMER"), 100L));
        assertEquals(100L, service.get(customer, 100L).id());
        assertEquals(100L, service.get(owner, 100L).id());
    }
}
