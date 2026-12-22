package com.kancrew.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CrewPresetInviteRequest(
        @NotBlank(message = "Crew group name is required")
        @Size(max = 80, message = "Crew group name must be at most 80 characters")
        String groupName
) {
}
