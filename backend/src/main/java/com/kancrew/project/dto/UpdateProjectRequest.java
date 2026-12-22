package com.kancrew.project.dto;

import jakarta.validation.constraints.Size;

public record UpdateProjectRequest(
        @Size(min = 1, max = 150, message = "Project name must be between 1 and 150 characters")
        String name,

        @Size(max = 10, message = "Key prefix must be at most 10 characters")
        String keyPrefix,

        @Size(max = 2000, message = "Description must be at most 2000 characters")
        String description,

        Boolean aiEnabled,
        Boolean allowMemberAi,
        Boolean emailNotify
) {
}
