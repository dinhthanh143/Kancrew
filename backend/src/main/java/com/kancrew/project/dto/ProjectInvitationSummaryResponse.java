package com.kancrew.project.dto;

import com.kancrew.project.InvitationStatus;
import com.kancrew.project.ProjectRole;

import java.time.Instant;
import java.util.UUID;

public record ProjectInvitationSummaryResponse(
        UUID id,
        UUID projectId,
        String projectName,
        String invitedByUsername,
        String targetEmail,
        String targetUsername,
        ProjectRole role,
        InvitationStatus status,
        Instant expiresAt,
        Instant createdAt
) {
}
