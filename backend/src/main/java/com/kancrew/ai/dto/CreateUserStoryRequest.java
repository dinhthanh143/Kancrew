package com.kancrew.ai.dto;

import com.kancrew.board.TaskPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateUserStoryRequest(
        @NotBlank(message = "User story title is required")
        @Size(max = 200, message = "Title must not exceed 200 characters")
        String title,
        @Size(max = 4000, message = "Description is too long")
        String description,
        @Size(max = 4000, message = "Acceptance criteria is too long")
        String acceptanceCriteria,
        TaskPriority priority
) {
}
