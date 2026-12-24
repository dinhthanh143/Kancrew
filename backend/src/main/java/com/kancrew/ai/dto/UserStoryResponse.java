package com.kancrew.ai.dto;

import com.kancrew.ai.UserStory;
import com.kancrew.board.TaskPriority;

import java.time.Instant;
import java.util.UUID;

public record UserStoryResponse(
        UUID id,
        UUID projectId,
        String title,
        String description,
        String acceptanceCriteria,
        TaskPriority priority,
        UUID createdBy,
        Instant createdAt
) {
    public static UserStoryResponse from(UserStory story) {
        return new UserStoryResponse(
                story.getId(),
                story.getProjectId(),
                story.getTitle(),
                story.getDescription(),
                story.getAcceptanceCriteria(),
                story.getPriority(),
                story.getCreatedBy(),
                story.getCreatedAt()
        );
    }
}
