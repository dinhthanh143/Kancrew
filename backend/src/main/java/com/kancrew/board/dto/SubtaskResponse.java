package com.kancrew.board.dto;

import com.kancrew.board.Subtask;

import java.time.Instant;
import java.util.UUID;

public record SubtaskResponse(
        UUID id,
        UUID taskId,
        String title,
        boolean isCompleted,
        int position,
        Instant createdAt
) {
    public static SubtaskResponse from(Subtask subtask) {
        return new SubtaskResponse(
                subtask.getId(),
                subtask.getTaskId(),
                subtask.getTitle(),
                subtask.isCompleted(),
                subtask.getPosition(),
                subtask.getCreatedAt()
        );
    }
}
