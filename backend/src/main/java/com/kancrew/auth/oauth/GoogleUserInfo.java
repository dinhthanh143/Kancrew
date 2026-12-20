package com.kancrew.auth.oauth;

public record GoogleUserInfo(
        String subject,
        String email,
        boolean emailVerified,
        String fullName,
        String avatarUrl
) {
}
