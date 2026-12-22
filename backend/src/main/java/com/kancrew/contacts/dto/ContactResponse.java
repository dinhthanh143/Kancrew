package com.kancrew.contacts.dto;

import com.kancrew.contacts.UserContact;
import com.kancrew.project.ProjectRole;

import java.time.Instant;
import java.util.UUID;

public record ContactResponse(
        UUID id,
        UUID ownerUserId,
        String aliasName,
        String email,
        String username,
        ProjectRole defaultRole,
        String groupName,
        Instant createdAt
) {
    public static ContactResponse from(UserContact contact) {
        return new ContactResponse(
                contact.getId(),
                contact.getOwnerUserId(),
                contact.getAliasName(),
                contact.getEmail(),
                contact.getUsername(),
                contact.getDefaultRole(),
                contact.getGroupName(),
                contact.getCreatedAt()
        );
    }
}
