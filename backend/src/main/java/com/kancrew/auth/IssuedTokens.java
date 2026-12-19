package com.kancrew.auth;

import java.util.UUID;

public record IssuedTokens(
        String accessToken,
        String rawRefreshToken,
        UUID familyId,
        UUID refreshTokenId,
        UUID userId
) {
    public IssuedTokens(String accessToken, String rawRefreshToken, UUID familyId, UUID refreshTokenId) {
        this(accessToken, rawRefreshToken, familyId, refreshTokenId, null);
    }
}
