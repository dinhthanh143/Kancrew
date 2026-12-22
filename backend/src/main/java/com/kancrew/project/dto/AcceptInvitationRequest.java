package com.kancrew.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AcceptInvitationRequest(
        @NotBlank(message = "Invitation token is required")
        @Size(max = 255, message = "Invitation token is too long")
        String token
) {
}
