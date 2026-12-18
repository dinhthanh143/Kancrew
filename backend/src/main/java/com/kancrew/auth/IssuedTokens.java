package com.kancrew.auth;

import java.util.UUID;

public record IssuedTokens(
        String accessToken,
        String rawRefreshToken,
        UUID familyId,
        UUID refreshTokenId
) {
}
