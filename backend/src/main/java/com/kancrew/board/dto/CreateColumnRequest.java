package com.kancrew.board.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateColumnRequest(
        @NotBlank(message = "Column name must not be blank")
        @Size(max = 80, message = "Column name must be at most 80 characters")
        String name,

        @Min(value = 1, message = "WIP limit must be greater than 0")
        Integer wipLimit,

        Boolean isDoneColumn
) {
}
