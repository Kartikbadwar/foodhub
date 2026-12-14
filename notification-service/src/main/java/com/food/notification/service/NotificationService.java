package com.food.notification.service;

import com.food.common.events.OrderEvent;
import com.food.common.events.PaymentEvent;
import com.food.notification.entity.Notification;
import com.food.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Turns events into notifications. "Sending the e-mail" is simulated by a log line; the notification is also
 * stored so the app can show it. Duplicate Kafka deliveries are ignored (unique event id).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    public record Content(String subject, String message) {}

    private final NotificationRepository repository;

    public void handle(OrderEvent e) {
        describe(e).ifPresent(c -> store(e.eventId(), e.userId(), e.userEmail(), c));
    }

    public void handle(PaymentEvent e) {
        describe(e).ifPresent(c -> store(e.eventId(), e.userId(), e.userEmail(), c));
    }

    private void store(String eventId, Long userId, String email, Content content) {
        if (repository.existsByEventId(eventId)) {
            return; // duplicate delivery
        }
        Notification n = new Notification();
        n.setUserId(userId);
        n.setUserEmail(email);
        n.setSubject(content.subject());
        n.setMessage(content.message());
        n.setEventId(eventId);
        try {
            repository.save(n);
            log.info("[EMAIL to {}] {} - {}", email, content.subject(), content.message());
        } catch (DataIntegrityViolationException duplicate) {
            log.debug("Event {} was processed concurrently, ignoring", eventId);
        }
    }

    static Optional<Content> describe(OrderEvent e) {
        String order = "Order #" + e.orderId();
        return switch (e.type()) {
            case OrderEvent.CREATED -> Optional.of(new Content(order + " placed",
                    "Your order from " + e.restaurantName() + " (Rs. " + e.amount() + ") is placed. Pay within 5 minutes to confirm it."));
            case OrderEvent.CONFIRMED -> Optional.of(new Content(order + " confirmed",
                    "Payment received. " + e.restaurantName() + " will start preparing your food."));
            case OrderEvent.CANCELLED -> Optional.of(new Content(order + " cancelled",
                    "Your order from " + e.restaurantName() + " was cancelled because " + reason(e.reason()) + "."
                            + (e.refundRequired() ? " A refund of Rs. " + e.amount() + " will be issued." : "")));
            case OrderEvent.STATUS_CHANGED -> Optional.of(new Content(order + " update",
                    "Your order from " + e.restaurantName() + " " + progress(e.status()) + "."));
            default -> Optional.empty();
        };
    }

    static Optional<Content> describe(PaymentEvent e) {
        String order = "order #" + e.orderId();
        return switch (e.type()) {
            case PaymentEvent.SUCCEEDED -> Optional.of(new Content("Payment received",
                    "We received Rs. " + e.amount() + " for " + order + " (transaction " + e.transactionId() + ")."));
            case PaymentEvent.FAILED -> Optional.of(new Content("Payment failed",
                    "The payment for " + order + " was declined, so the order was cancelled."));
            case PaymentEvent.REFUNDED -> Optional.of(new Content("Refund issued",
                    "Rs. " + e.amount() + " was refunded for " + order + "."));
            default -> Optional.empty();
        };
    }

    private static String reason(String reason) {
        if (reason == null) return "of an unknown reason";
        return switch (reason) {
            case "PAYMENT_FAILED" -> "the payment failed";
            case "PAYMENT_TIMEOUT" -> "it was not paid in time";
            case "USER_CANCELLED" -> "you cancelled it";
            case "PAID_AFTER_CANCEL" -> "the payment arrived after the order was already cancelled";
            default -> "of " + reason.toLowerCase().replace('_', ' ');
        };
    }

    private static String progress(String status) {
        if (status == null) return "was updated";
        return switch (status) {
            case "PREPARING" -> "is being prepared";
            case "OUT_FOR_DELIVERY" -> "is out for delivery";
            case "DELIVERED" -> "has been delivered. Enjoy your meal!";
            default -> "is now " + status.toLowerCase().replace('_', ' ');
        };
    }
}
