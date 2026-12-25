package com.kancrew.admin.dto;

import com.kancrew.auth.SystemRole;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(
        @NotNull(message = "System role is required")
        SystemRole systemRole
) {
}
