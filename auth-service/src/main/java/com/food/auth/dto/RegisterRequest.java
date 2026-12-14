package com.food.auth.dto;

import com.food.auth.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** role may be CUSTOMER (default) or RESTAURANT_OWNER. ADMIN accounts cannot be self-registered. */
public record RegisterRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 100, message = "must be at least 8 characters") String password,
        Role role) {
}
