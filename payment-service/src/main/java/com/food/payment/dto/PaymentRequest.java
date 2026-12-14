package com.food.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** simulateFailure lets you demo a declined payment (and the Saga compensation) without a real gateway. */
public record PaymentRequest(@NotNull Long orderId,
                             @NotBlank @Size(max = 30) String method,
                             @NotBlank @Size(max = 100) String idempotencyKey,
                             Boolean simulateFailure) {
}
