package com.food.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

public record CreateOrderRequest(
        @NotNull Long restaurantId,
        @NotEmpty @Size(max = 30) @Valid List<Line> items,
        @NotBlank @Size(max = 500) String deliveryAddress) {

    public record Line(@NotNull Long menuItemId, @Min(1) @Max(20) int quantity) {}
}
