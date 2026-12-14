package com.food.payment;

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
import com.food.payment.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PaymentServiceTest {

    private final PayableRepository payables = mock(PayableRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final OutboxService outbox = mock(OutboxService.class);
    private final PaymentService service = new PaymentService(payables, payments, outbox);

    private final CurrentUser customer = new CurrentUser(5L, "asha@x.com", "CUSTOMER");
    private Payable payable;

    @BeforeEach
    void setUp() {
        payable = new Payable();
        payable.setOrderId(100L);
        payable.setUserId(5L);
        payable.setUserEmail("asha@x.com");
        payable.setAmount(new BigDecimal("310.00"));
        when(payables.findByIdForUpdate(100L)).thenReturn(Optional.of(payable));
        when(payments.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(payments.save(any(Payment.class))).thenAnswer(i -> {
            Payment p = i.getArgument(0);
            p.setId(1L);
            return p;
        });
    }

    private static String anyString() { return org.mockito.ArgumentMatchers.anyString(); }

    private PaymentEvent published() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(outbox).publish(eq(Topics.PAYMENT_EVENTS), eq("100"), captor.capture());
        return (PaymentEvent) captor.getValue();
    }

    private OrderEvent orderEvent(String type, boolean refund) {
        return OrderEvent.of(type, 100L, 5L, "asha@x.com", new BigDecimal("310.00"), "Spice Garden", "X", "USER_CANCELLED", refund);
    }

    // ---------- paying ----------

    @Test
    void successfulPaymentChargesTheStoredAmountAndPublishesSucceeded() {
        PaymentResponse res = service.pay(customer, new PaymentRequest(100L, "UPI", "k1", false));

        assertEquals(PaymentStatus.SUCCESS, res.status());
        assertEquals(0, new BigDecimal("310.00").compareTo(res.amount()));
        assertNotNull(res.transactionId());
        assertEquals(PayableStatus.PAID, payable.getStatus());
        PaymentEvent event = published();
        assertEquals(PaymentEvent.SUCCEEDED, event.type());
        assertEquals(res.transactionId(), event.transactionId());
    }

    @Test
    void declinedPaymentPublishesFailedAndClosesThePayable() {
        PaymentResponse res = service.pay(customer, new PaymentRequest(100L, "CARD", "k2", true));

        assertEquals(PaymentStatus.FAILED, res.status());
        assertNull(res.transactionId());
        assertEquals(PayableStatus.CANCELLED, payable.getStatus());
        assertEquals(PaymentEvent.FAILED, published().type());
    }

    @Test
    void retryWithTheSameIdempotencyKeyReturnsTheOriginalPaymentWithoutCharging() {
        Payment previous = new Payment();
        previous.setId(77L);
        previous.setOrderId(100L);
        previous.setAmount(new BigDecimal("310.00"));
        previous.setStatus(PaymentStatus.SUCCESS);
        previous.setTransactionId("TXN-OLD");
        when(payments.findByIdempotencyKey("k1")).thenReturn(Optional.of(previous));

        PaymentResponse res = service.pay(customer, new PaymentRequest(100L, "UPI", "k1", false));

        assertEquals(77L, res.paymentId());
        verify(payments, never()).save(any());
        verifyNoInteractions(outbox);
    }

    @Test
    void aKeyUsedForAnotherOrderIsRejected() {
        Payment previous = new Payment();
        previous.setOrderId(999L);
        when(payments.findByIdempotencyKey("k1")).thenReturn(Optional.of(previous));
        assertThrows(ConflictException.class, () -> service.pay(customer, new PaymentRequest(100L, "UPI", "k1", false)));
    }

    @Test
    void cannotPaySomeoneElsesOrder() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.pay(new CurrentUser(77L, "x@x.com", "CUSTOMER"), new PaymentRequest(100L, "UPI", "k4", false)));
    }

    // ---------- saga: order events ----------

    @Test
    void orderCreatedMakesTheOrderPayable() {
        when(payables.existsById(100L)).thenReturn(false);
        service.handleOrderEvent(orderEvent(OrderEvent.CREATED, false));
        verify(payables).save(argThat(p -> p.getOrderId().equals(100L) && p.getAmount().compareTo(new BigDecimal("310.00")) == 0
                && p.getStatus() == PayableStatus.OPEN));
    }

    @Test
    void aDuplicateOrderCreatedEventIsIgnored() {
        when(payables.existsById(100L)).thenReturn(true);
        service.handleOrderEvent(orderEvent(OrderEvent.CREATED, false));
        verify(payables, never()).save(any());
    }

    @Test
    void cancellingAnUnpaidOrderClosesThePayable() {
        service.handleOrderEvent(orderEvent(OrderEvent.CANCELLED, false));
        assertEquals(PayableStatus.CANCELLED, payable.getStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void cancellingAPaidOrderWithRefundRefundsThePayment() {
        payable.setStatus(PayableStatus.PAID);
        Payment paid = new Payment();
        paid.setStatus(PaymentStatus.SUCCESS);
        when(payments.findByOrderIdAndStatus(100L, PaymentStatus.SUCCESS)).thenReturn(List.of(paid));

        service.handleOrderEvent(orderEvent(OrderEvent.CANCELLED, true));

        assertEquals(PaymentStatus.REFUNDED, paid.getStatus());
        assertEquals(PayableStatus.REFUNDED, payable.getStatus());
        assertEquals(PaymentEvent.REFUNDED, published().type());
    }

    @Test
    void cancellationWithoutRefundLeavesAPaidPaymentAlone() {
        payable.setStatus(PayableStatus.PAID);
        service.handleOrderEvent(orderEvent(OrderEvent.CANCELLED, false));
        assertEquals(PayableStatus.PAID, payable.getStatus());
        verifyNoInteractions(outbox);
    }

    @Test
    void aDuplicateCancellationAfterRefundDoesNothing() {
        payable.setStatus(PayableStatus.REFUNDED);
        service.handleOrderEvent(orderEvent(OrderEvent.CANCELLED, true));
        verifyNoInteractions(outbox);
    }
}
