package com.kancrew.auth.dto;

import java.time.Instant;
import java.util.UUID;

public record ActiveSessionResponse(
        UUID id,
        String userAgent,
        String ipAddress,
        Instant lastUsedAt,
        Instant createdAt,
        Instant expiresAt,
        boolean current
) {
}
