package com.kancrew.admin.dto;

import java.time.Instant;
import java.util.UUID;

public record AdminAiKillSwitchResponse(
        boolean enabled,
        String reason,
        Instant updatedAt,
        UUID updatedBy
) {
}
