package com.food.payment.messaging;

import com.food.common.events.OrderEvent;
import com.food.common.events.Topics;
import com.food.payment.service.PaymentService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class OrderEventListener {

    private final PaymentService paymentService;
    private final JsonMapper jsonMapper;

    public OrderEventListener(PaymentService paymentService, JsonMapper jsonMapper) {
        this.paymentService = paymentService;
        this.jsonMapper = jsonMapper;
    }

    /** A message that keeps failing is retried 3 times, then moved to order-events.DLT (see KafkaConsumerConfig). */
    @KafkaListener(topics = Topics.ORDER_EVENTS, groupId = "payment-service")
    public void onMessage(String message) {
        paymentService.handleOrderEvent(jsonMapper.readValue(message, OrderEvent.class));
    }
}
