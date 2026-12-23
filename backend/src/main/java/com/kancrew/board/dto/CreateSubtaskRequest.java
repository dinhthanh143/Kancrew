package com.kancrew.board.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateSubtaskRequest(
        @NotBlank(message = "Subtask title must not be blank")
        @Size(max = 255, message = "Subtask title must be at most 255 characters")
        String title
) {
}
