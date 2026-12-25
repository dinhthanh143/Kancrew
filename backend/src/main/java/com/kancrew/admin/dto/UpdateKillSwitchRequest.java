package com.kancrew.admin.dto;

import jakarta.validation.constraints.Size;

public record UpdateKillSwitchRequest(
        boolean enabled,
        @Size(max = 300, message = "Reason must be at most 300 characters")
        String reason
) {
}
