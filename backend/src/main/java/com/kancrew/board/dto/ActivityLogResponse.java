package com.kancrew.board.dto;

import com.kancrew.board.ActivityActorType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ActivityLogResponse(
        UUID id,
        UUID projectId,
        UUID taskId,
        UUID actorUserId,
        String actorUsername,
        ActivityActorType actorType,
        String action,
        Map<String, Object> details,
        Instant createdAt
) {
}
