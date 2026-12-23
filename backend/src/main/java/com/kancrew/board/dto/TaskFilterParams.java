package com.kancrew.board.dto;

import com.kancrew.board.TaskPriority;

import java.util.UUID;

public record TaskFilterParams(
        String q,
        String assignee,
        UUID columnId,
        TaskPriority priority,
        Boolean overdue,
        Boolean blocked
) {
}
