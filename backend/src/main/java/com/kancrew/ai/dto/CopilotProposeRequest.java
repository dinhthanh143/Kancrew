package com.kancrew.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CopilotProposeRequest(
        @NotBlank(message = "Copilot instruction must not be blank")
        @Size(max = 1000, message = "Instruction must not exceed 1000 characters")
        String message
) {
}
