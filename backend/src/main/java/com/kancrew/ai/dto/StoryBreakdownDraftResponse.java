package com.kancrew.ai.dto;

import com.kancrew.board.TaskPriority;

import java.math.BigDecimal;
import java.util.UUID;

public record StoryBreakdownDraftResponse(
        String tempId,
        String title,
        String description,
        TaskPriority priority,
        BigDecimal estimateHours,
        UUID columnId,
        UUID assigneeId,
        String suggestedAssigneeUsername
) {
}
