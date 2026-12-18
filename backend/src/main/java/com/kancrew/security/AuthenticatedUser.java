package com.kancrew.security;

import com.kancrew.auth.SystemRole;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String username,
        SystemRole systemRole,
        String jti
) {
}
