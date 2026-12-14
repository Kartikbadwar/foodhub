package com.food.notification;

import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.notification.entity.Notification;
import com.food.notification.repository.NotificationRepository;
import com.food.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class NotificationServiceTest {

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationService service = new NotificationService(repository);

    private OrderEvent order(String type, String status, String reason, boolean refund) {
        return OrderEvent.of(type, 100L, 5L, "asha@x.com", new BigDecimal("310.00"), "Spice Garden", status, reason, refund);
    }

    private Notification saved() {
        var captor = org.mockito.ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void orderPlacedStoresANotificationForTheCustomer() {
        service.handle(order(OrderEvent.CREATED, "PENDING_PAYMENT", null, false));
        Notification n = saved();
        assertEquals(5L, n.getUserId());
        assertEquals("asha@x.com", n.getUserEmail());
        assertTrue(n.getSubject().contains("#100"));
        assertTrue(n.getMessage().contains("Spice Garden"));
    }

    @Test
    void cancelledWithRefundMentionsTheRefund() {
        service.handle(order(OrderEvent.CANCELLED, "CANCELLED", "USER_CANCELLED", true));
        Notification n = saved();
        assertTrue(n.getMessage().contains("you cancelled it"));
        assertTrue(n.getMessage().contains("refund"));
    }

    @Test
    void cancelledForTimeoutExplainsWhy() {
        service.handle(order(OrderEvent.CANCELLED, "CANCELLED", "PAYMENT_TIMEOUT", false));
        assertTrue(saved().getMessage().contains("not paid in time"));
    }

    @Test
    void statusChangesAreDescribed() {
        service.handle(order(OrderEvent.STATUS_CHANGED, "OUT_FOR_DELIVERY", null, false));
        assertTrue(saved().getMessage().contains("out for delivery"));
    }

    @Test
    void paymentEventsBecomeNotificationsToo() {
        service.handle(PaymentEvent.of(PaymentEvent.SUCCEEDED, 100L, 5L, "asha@x.com", new BigDecimal("310.00"), "TXN-9", null));
        assertTrue(saved().getMessage().contains("TXN-9"));
    }

    @Test
    void aDuplicateEventIsIgnored() {
        OrderEvent event = order(OrderEvent.CREATED, "PENDING_PAYMENT", null, false);
        when(repository.existsByEventId(event.eventId())).thenReturn(true);
        service.handle(event);
        verify(repository, never()).save(any());
    }

    @Test
    void aRaceOnTheUniqueEventIdIsSwallowed() {
        when(repository.save(any(Notification.class))).thenThrow(new DataIntegrityViolationException("duplicate"));
        assertDoesNotThrow(() -> service.handle(order(OrderEvent.CREATED, "PENDING_PAYMENT", null, false)));
    }

    @Test
    void unknownEventTypesProduceNothing() {
        service.handle(order("SOMETHING_NEW", "X", null, false));
        verifyNoInteractions(repository);
    }
}
