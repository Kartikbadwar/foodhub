package com.food.notification.dto;

import com.food.notification.entity.Notification;

import java.time.Instant;

public record NotificationResponse(Long id, String subject, String message, Instant createdAt) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getSubject(), n.getMessage(), n.getCreatedAt());
    }
}
