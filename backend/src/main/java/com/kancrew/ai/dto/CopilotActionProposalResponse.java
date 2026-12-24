package com.kancrew.ai.dto;

import com.kancrew.ai.CopilotActionType;
import com.kancrew.board.TaskPriority;

import java.util.UUID;

public record CopilotActionProposalResponse(
        UUID projectId,
        CopilotActionType actionType,
        String summary,
        boolean requiresConfirmation,
        boolean allowedForCurrentUser,
        boolean usedFallback,
        String fallbackReason,
        UUID taskId,
        String taskKey,
        String title,
        String description,
        TaskPriority priority,
        UUID targetColumnId,
        String targetColumnName,
        UUID assigneeId,
        String assigneeUsername,
        String blockedReason
) {
}
