package com.kancrew.ai.dto;

import jakarta.validation.constraints.Size;

import java.util.UUID;

public record StoryBreakdownPreviewRequest(
        UUID storyId,
        @Size(max = 200, message = "Custom title must not exceed 200 characters")
        String customTitle,
        @Size(max = 4000, message = "Custom description is too long")
        String customDescription,
        @Size(max = 2000, message = "Additional context is too long")
        String customContext
) {
}
