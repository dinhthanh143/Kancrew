package com.kancrew.contacts.dto;

import com.kancrew.project.ProjectRole;
import jakarta.validation.constraints.Size;

public record UpdateContactRequest(
        @Size(max = 120, message = "Alias name must be at most 120 characters")
        String aliasName,

        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @Size(max = 31, message = "Username must be at most 30 characters")
        String username,

        ProjectRole defaultRole,

        @Size(max = 80, message = "Group name must be at most 80 characters")
        String groupName
) {
}
