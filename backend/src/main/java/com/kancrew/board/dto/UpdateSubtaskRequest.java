package com.kancrew.board.dto;

import jakarta.validation.constraints.Size;

public record UpdateSubtaskRequest(
        @Size(max = 255, message = "Subtask title must be at most 255 characters")
        String title,

        Boolean isCompleted
) {
}
