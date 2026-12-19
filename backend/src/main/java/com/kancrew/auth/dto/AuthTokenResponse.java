package com.kancrew.auth.dto;

public record AuthTokenResponse(
        String accessToken,
        long expiresInSeconds,
        UserResponse user
) {
}
