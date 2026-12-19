package com.kancrew.auth.dto;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserStatus;

import java.util.UUID;

public record UserResponse(
        UUID id,
        String username,
        String email,
        String fullName,
        String avatarUrl,
        SystemRole systemRole,
        UserStatus status,
        boolean emailVerified,
        boolean onboardingCompleted
) {
    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getAvatarUrl(),
                user.getSystemRole(),
                user.getStatus(),
                user.isEmailVerified(),
                user.isOnboardingCompleted()
        );
    }
}
