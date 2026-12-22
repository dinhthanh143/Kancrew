package com.kancrew.project.dto;

import com.kancrew.project.ProjectRole;

import java.time.Instant;
import java.util.UUID;

public record ProjectMemberResponse(
        UUID id,
        UUID projectId,
        UUID userId,
        String username,
        String fullName,
        String email,
        ProjectRole role,
        Instant joinedAt
) {
}
