package com.kancrew.board.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ReorderSubtasksRequest(
        @NotEmpty(message = "subtaskIds must not be empty")
        List<@NotNull(message = "subtaskId must not be null") UUID> subtaskIds
) {
}
