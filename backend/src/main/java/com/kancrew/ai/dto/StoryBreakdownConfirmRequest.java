package com.kancrew.ai.dto;

import com.kancrew.board.TaskPriority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record StoryBreakdownConfirmRequest(
        UUID storyId,
        @NotEmpty(message = "At least one task must be selected")
        @Size(max = 30, message = "Maximum 30 tasks per AI breakdown batch")
        List<@Valid ConfirmTaskItem> tasks
) {
    public record ConfirmTaskItem(
            @NotBlank(message = "Task title is required")
            @Size(max = 255, message = "Task title must not exceed 255 characters")
            String title,
            @Size(max = 10000, message = "Description is too long")
            String description,
            TaskPriority priority,
            BigDecimal estimateHours,
            @NotNull(message = "Target columnId is required")
            UUID columnId,
            UUID assigneeId
    ) {
    }
}
