package com.food.common.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Published by order-service on "order-events". eventId lets consumers ignore duplicates. */
public record OrderEvent(String eventId, String type, Long orderId, Long userId, String userEmail,
                         BigDecimal amount, String restaurantName, String status, String reason,
                         boolean refundRequired, Instant occurredAt) {

    public static final String CREATED = "ORDER_CREATED";
    public static final String CONFIRMED = "ORDER_CONFIRMED";
    public static final String CANCELLED = "ORDER_CANCELLED";
    public static final String STATUS_CHANGED = "ORDER_STATUS_CHANGED";

    public static OrderEvent of(String type, Long orderId, Long userId, String userEmail, BigDecimal amount,
                                String restaurantName, String status, String reason, boolean refundRequired) {
        return new OrderEvent(UUID.randomUUID().toString(), type, orderId, userId, userEmail, amount,
                restaurantName, status, reason, refundRequired, Instant.now());
    }
}
