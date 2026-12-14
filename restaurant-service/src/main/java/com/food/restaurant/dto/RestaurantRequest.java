package com.food.restaurant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RestaurantRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 1000) String description,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 300) String address,
        @Size(max = 500) @Pattern(regexp = "^$|^(https?://|/).+", message = "must be an http(s) link or a /path") String imageUrl) {
}
