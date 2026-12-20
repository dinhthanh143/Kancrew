package com.kancrew.auth.oauth;

import com.kancrew.auth.validation.ValidUsername;
import jakarta.validation.constraints.NotBlank;

public record GoogleOnboardingRequest(
        @NotBlank(message = "Username is required")
        @ValidUsername
        String username
) {
}
