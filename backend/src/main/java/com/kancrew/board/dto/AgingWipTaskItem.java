package com.kancrew.board.dto;

import com.kancrew.board.TaskPriority;

import java.util.UUID;

public record AgingWipTaskItem(
        UUID taskId,
        String taskKey,
        String title,
        UUID columnId,
        String columnName,
        String assigneeUsername,
        TaskPriority priority,
        boolean blocked,
        double ageDays
) {
}
