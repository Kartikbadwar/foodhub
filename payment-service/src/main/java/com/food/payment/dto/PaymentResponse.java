package com.food.payment.dto;

import com.food.payment.entity.Payment;
import com.food.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(Long paymentId, Long orderId, PaymentStatus status, String transactionId,
                              BigDecimal amount, Instant createdAt) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getId(), p.getOrderId(), p.getStatus(), p.getTransactionId(), p.getAmount(), p.getCreatedAt());
    }
}
