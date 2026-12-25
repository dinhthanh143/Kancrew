package com.kancrew.admin.dto;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserStatus;

import java.time.Instant;
import java.util.UUID;

public record AdminUserResponse(
        UUID id,
        String username,
        String email,
        String fullName,
        String avatarUrl,
        SystemRole systemRole,
        UserStatus status,
        boolean emailVerified,
        Instant lockedUntil,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminUserResponse from(User user) {
        return new AdminUserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getAvatarUrl(),
                user.getSystemRole(),
                user.getStatus(),
                user.isEmailVerified(),
                user.getLockedUntil(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
