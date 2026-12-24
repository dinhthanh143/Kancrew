package com.kancrew.ai.dto;

import com.kancrew.ai.CopilotActionType;
import com.kancrew.board.dto.TaskResponse;

import java.util.UUID;

public record CopilotConfirmResponse(
        UUID projectId,
        CopilotActionType actionType,
        String message,
        TaskResponse affectedTask
) {
}
