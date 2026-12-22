package com.kancrew.contacts.dto;

import java.util.UUID;

public record RecentCollaboratorResponse(
        UUID userId,
        String username,
        String fullName,
        String email,
        String avatarUrl,
        long sharedProjectCount
) {
}
