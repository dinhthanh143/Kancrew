package com.kancrew.board.dto;

import com.kancrew.auth.User;
import com.kancrew.board.Task;
import com.kancrew.board.TaskPriority;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TaskResponse(
        UUID id,
        UUID projectId,
        UUID columnId,
        UUID storyId,
        UUID assigneeId,
        String assigneeUsername,
        String assigneeFullName,
        String taskKey,
        String title,
        String description,
        TaskPriority priority,
        Instant dueDate,
        BigDecimal estimateHours,
        int position,
        boolean isBlocked,
        String blockedReason,
        boolean createdByAi,
        Instant movedToColumnAt,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static TaskResponse from(Task task, User assignee) {
        return new TaskResponse(
                task.getId(),
                task.getProjectId(),
                task.getColumnId(),
                task.getStoryId(),
                task.getAssigneeId(),
                assignee != null ? assignee.getUsername() : null,
                assignee != null ? assignee.getFullName() : null,
                task.getTaskKey(),
                task.getTitle(),
                task.getDescription() != null ? task.getDescription() : "",
                task.getPriority(),
                task.getDueDate(),
                task.getEstimateHours(),
                task.getPosition(),
                task.isBlocked(),
                task.getBlockedReason(),
                task.isCreatedByAi(),
                task.getMovedToColumnAt(),
                task.getCompletedAt(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
