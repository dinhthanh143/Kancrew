package com.kancrew.admin.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record AdminAuditLogResponse(
        UUID id,
        UUID actorUserId,
        String actorUsername,
        String action,
        String targetType,
        String targetId,
        Map<String, Object> metadata,
        String ipAddress,
        Instant createdAt
) {
}
