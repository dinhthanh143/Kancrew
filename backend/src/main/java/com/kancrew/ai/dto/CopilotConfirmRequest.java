package com.kancrew.ai.dto;

import com.kancrew.ai.CopilotActionType;
import com.kancrew.board.TaskPriority;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CopilotConfirmRequest(
        @NotNull(message = "Action type is required")
        CopilotActionType actionType,
        UUID taskId,
        @Size(max = 255, message = "Title must not exceed 255 characters")
        String title,
        @Size(max = 5000, message = "Description is too long")
        String description,
        TaskPriority priority,
        UUID targetColumnId,
        UUID assigneeId,
        @Size(max = 1000, message = "Blocked reason is too long")
        String blockedReason
) {
}
