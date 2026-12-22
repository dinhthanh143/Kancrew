package com.kancrew.project.dto;

import com.kancrew.project.ProjectRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InviteMemberRequest(
        @NotBlank(message = "Invite identifier (@username or email) is required")
        @Size(max = 255, message = "Invite identifier must be at most 255 characters")
        String identifier,

        @NotNull(message = "Role is required")
        ProjectRole role
) {
}
