package com.kancrew.auth.oauth;

public record GoogleLoginRequest(
        String idToken,
        String code,
        String redirectUri
) {
}
