package com.kancrew.board.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCommentRequest(
        @NotBlank(message = "Comment content must not be blank")
        @Size(max = 5000, message = "Comment content must be at most 5000 characters")
        String content
) {
}
