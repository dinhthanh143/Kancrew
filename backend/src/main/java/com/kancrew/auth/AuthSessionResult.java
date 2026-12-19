package com.kancrew.auth;

import com.kancrew.auth.dto.AuthTokenResponse;

public record AuthSessionResult(
        AuthTokenResponse response,
        String rawRefreshToken
) {
}
