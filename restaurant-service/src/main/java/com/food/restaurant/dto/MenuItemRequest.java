package com.food.restaurant.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record MenuItemRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 500) String description,
        @NotNull @DecimalMin("0.01") BigDecimal price,
        Boolean available,
        Boolean veg,
        @Size(max = 500) @Pattern(regexp = "^$|^(https?://|/).+", message = "must be an http(s) link or a /path") String imageUrl) {
}
