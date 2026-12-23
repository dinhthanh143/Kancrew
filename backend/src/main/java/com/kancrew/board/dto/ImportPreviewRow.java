package com.kancrew.board.dto;

import com.kancrew.board.TaskPriority;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ImportPreviewRow(
        int rowNumber,
        String title,
        String columnName,
        String description,
        TaskPriority priority,
        Instant dueDate,
        BigDecimal estimateHours,
        String assigneeUsername,
        List<ImportSubtaskItem> subtasks,
        boolean valid,
        boolean formulaSanitized,
        List<String> warnings
) {
}
