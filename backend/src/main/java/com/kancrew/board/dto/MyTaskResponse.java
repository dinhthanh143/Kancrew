package com.kancrew.board.dto;

import com.kancrew.board.TaskPriority;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MyTaskResponse(
        UUID id,
        UUID projectId,
        String projectName,
        String projectKeyPrefix,
        UUID columnId,
        String columnName,
        boolean isDoneColumn,
        String taskKey,
        String title,
        TaskPriority priority,
        Instant dueDate,
        BigDecimal estimateHours,
        boolean isBlocked,
        String blockedReason,
        Instant movedToColumnAt,
        Instant completedAt
) {
}
