package com.kancrew.project.dto;

import com.kancrew.project.Project;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;

import java.time.Instant;
import java.util.UUID;

public record ProjectResponse(
        UUID id,
        String keyPrefix,
        String name,
        String description,
        UUID ownerId,
        boolean aiEnabled,
        boolean allowMemberAi,
        int aiMonthlyQuota,
        long aiTokensUsedThisMonth,
        boolean emailNotify,
        ProjectStatus status,
        ProjectRole myRole,
        long memberCount,
        long taskCount,
        long overdueCount,
        long blockedCount,
        Instant createdAt
) {
    public static ProjectResponse from(Project project, ProjectRole myRole, long memberCount) {
        return new ProjectResponse(
                project.getId(),
                project.getKeyPrefix(),
                project.getName(),
                project.getDescription() != null ? project.getDescription() : "",
                project.getOwnerId(),
                project.isAiEnabled(),
                project.isAllowMemberAi(),
                project.getAiMonthlyQuota(),
                0L,
                project.isEmailNotify(),
                project.getStatus(),
                myRole,
                memberCount,
                0L,
                0L,
                0L,
                project.getCreatedAt()
        );
    }
}
