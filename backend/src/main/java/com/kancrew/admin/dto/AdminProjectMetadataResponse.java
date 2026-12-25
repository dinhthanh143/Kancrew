package com.kancrew.admin.dto;

import com.kancrew.project.ProjectStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Strictly metadata-only view of a project for SYSTEM_ADMIN oversight.
 * Never includes private board columns, task titles, descriptions, or comments.
 */
public record AdminProjectMetadataResponse(
        UUID id,
        String keyPrefix,
        String name,
        UUID ownerId,
        String ownerUsername,
        ProjectStatus status,
        boolean aiEnabled,
        boolean allowMemberAi,
        int aiMonthlyQuota,
        long aiTokensUsedThisMonth,
        long memberCount,
        long taskCount,
        Instant createdAt,
        Instant updatedAt
) {
}
