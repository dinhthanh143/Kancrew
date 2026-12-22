package com.kancrew.board.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ReorderColumnsRequest(
        @NotEmpty(message = "columnIds must not be empty")
        List<@NotNull(message = "columnId must not be null") UUID> columnIds
) {
}
