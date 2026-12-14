package com.food.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Published by payment-service on "payment-events". */
public record PaymentEvent(String eventId, String type, Long orderId, Long userId, String userEmail,
                           BigDecimal amount, String transactionId, String reason, Instant occurredAt) {

    public static final String SUCCEEDED = "PAYMENT_SUCCEEDED";
    public static final String FAILED = "PAYMENT_FAILED";
    public static final String REFUNDED = "PAYMENT_REFUNDED";

    public static PaymentEvent of(String type, Long orderId, Long userId, String userEmail, BigDecimal amount,
                                  String transactionId, String reason) {
        return new PaymentEvent(UUID.randomUUID().toString(), type, orderId, userId, userEmail, amount,
                transactionId, reason, Instant.now());
    }
}
