package com.kancrew.admin.dto;

import com.kancrew.auth.UserStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserStatusRequest(
        @NotNull(message = "Status is required")
        UserStatus status,

        @Size(max = 300, message = "Reason must be at most 300 characters")
        String reason
) {
}
