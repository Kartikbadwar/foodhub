package com.food.order.messaging;

import com.food.common.events.PaymentEvent;
import com.food.common.events.Topics;
import com.food.order.service.OrderService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentEventListener {

    private final OrderService orderService;
    private final JsonMapper jsonMapper;

    public PaymentEventListener(OrderService orderService, JsonMapper jsonMapper) {
        this.orderService = orderService;
        this.jsonMapper = jsonMapper;
    }

    /** A message that keeps failing is retried 3 times, then moved to payment-events.DLT (see KafkaConsumerConfig). */
    @KafkaListener(topics = Topics.PAYMENT_EVENTS, groupId = "order-service")
    public void onMessage(String message) {
        orderService.handlePaymentEvent(jsonMapper.readValue(message, PaymentEvent.class));
    }
}
