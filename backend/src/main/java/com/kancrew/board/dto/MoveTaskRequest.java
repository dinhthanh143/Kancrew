package com.kancrew.board.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record MoveTaskRequest(
        @NotNull(message = "targetColumnId is required")
        UUID targetColumnId,

        @Min(value = 0, message = "targetPosition must be non-negative")
        Integer targetPosition
) {
}
