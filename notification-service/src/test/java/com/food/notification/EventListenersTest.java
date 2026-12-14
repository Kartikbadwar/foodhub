package com.food.notification;

import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.notification.messaging.EventListeners;
import com.food.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EventListenersTest {

    private final NotificationService service = mock(NotificationService.class);
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final EventListeners listeners = new EventListeners(service, mapper);

    @Test
    void orderMessagesAreParsedAndHandled() {
        OrderEvent sent = OrderEvent.of(OrderEvent.CREATED, 8L, 3L, "a@b.com", new BigDecimal("300.00"),
                "Spice Garden", "PENDING_PAYMENT", null, false);

        listeners.onOrderEvent(mapper.writeValueAsString(sent));

        ArgumentCaptor<OrderEvent> received = ArgumentCaptor.forClass(OrderEvent.class);
        verify(service).handle(received.capture());
        assertEquals(sent.eventId(), received.getValue().eventId());
        assertEquals("Spice Garden", received.getValue().restaurantName());
    }

    @Test
    void paymentMessagesAreParsedAndHandled() {
        PaymentEvent sent = PaymentEvent.of(PaymentEvent.SUCCEEDED, 8L, 3L, "a@b.com", new BigDecimal("300.00"), "tx-9", null);

        listeners.onPaymentEvent(mapper.writeValueAsString(sent));

        ArgumentCaptor<PaymentEvent> received = ArgumentCaptor.forClass(PaymentEvent.class);
        verify(service).handle(received.capture());
        assertEquals("tx-9", received.getValue().transactionId());
    }
}
