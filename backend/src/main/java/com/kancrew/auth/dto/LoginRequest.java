package com.kancrew.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank(message = "Email or @username is required")
        @Size(max = 255, message = "Identifier is too long")
        String identifier,

        @NotBlank(message = "Password is required")
        @Size(max = 100, message = "Password is too long")
        String password
) {
}
