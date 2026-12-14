package com.food.notification.messaging;

import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.common.events.Topics;
import com.food.notification.service.NotificationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Listens to both topics. Failing messages are retried 3 times and then parked in "<topic>.DLT". */
@Component
public class EventListeners {

    private final NotificationService service;
    private final JsonMapper jsonMapper;

    public EventListeners(NotificationService service, JsonMapper jsonMapper) {
        this.service = service;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = Topics.ORDER_EVENTS, groupId = "notification-service")
    public void onOrderEvent(String message) {
        service.handle(jsonMapper.readValue(message, OrderEvent.class));
    }

    @KafkaListener(topics = Topics.PAYMENT_EVENTS, groupId = "notification-service")
    public void onPaymentEvent(String message) {
        service.handle(jsonMapper.readValue(message, PaymentEvent.class));
    }
}
