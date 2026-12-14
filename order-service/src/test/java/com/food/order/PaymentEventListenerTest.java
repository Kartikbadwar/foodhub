package com.food.order;

import com.food.common.events.PaymentEvent;
import com.food.order.messaging.PaymentEventListener;
import com.food.order.service.OrderService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PaymentEventListenerTest {

    @Test
    void aKafkaMessageIsParsedAndHandedToTheOrderService() {
        OrderService service = mock(OrderService.class);
        JsonMapper mapper = JsonMapper.builder().build();
        PaymentEventListener listener = new PaymentEventListener(service, mapper);
        PaymentEvent sent = PaymentEvent.of(PaymentEvent.FAILED, 11L, 3L, "a@b.com", new BigDecimal("250.00"), null, "declined");

        listener.onMessage(mapper.writeValueAsString(sent));

        ArgumentCaptor<PaymentEvent> received = ArgumentCaptor.forClass(PaymentEvent.class);
        verify(service).handlePaymentEvent(received.capture());
        assertEquals(sent.eventId(), received.getValue().eventId());
        assertEquals(11L, received.getValue().orderId());
        assertEquals(PaymentEvent.FAILED, received.getValue().type());
    }
}
