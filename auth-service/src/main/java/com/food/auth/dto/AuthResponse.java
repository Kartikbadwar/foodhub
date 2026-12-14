package com.food.auth.dto;

public record AuthResponse(String accessToken, String refreshToken, String tokenType, long expiresInMs,
                           Long userId, String email, String role) {
}
