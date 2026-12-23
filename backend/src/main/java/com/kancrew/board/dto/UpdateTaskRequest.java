package com.kancrew.board.dto;

import com.kancrew.board.TaskPriority;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record UpdateTaskRequest(
        @Size(max = 255, message = "Task title must be at most 255 characters")
        String title,

        @Size(max = 10000, message = "Description is too long")
        String description,

        UUID assigneeId,

        Boolean clearAssignee,

        TaskPriority priority,

        Instant dueDate,

        @DecimalMin(value = "0.0", inclusive = false, message = "Estimate hours must be positive")
        BigDecimal estimateHours,

        Boolean clearDueDate,

        Boolean isBlocked,

        @Size(max = 2000, message = "Blocked reason is too long")
        String blockedReason,

        Boolean clearBlockedReason
) {
}
