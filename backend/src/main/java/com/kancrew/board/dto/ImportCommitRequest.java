package com.kancrew.board.dto;

import com.kancrew.board.TaskPriority;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ImportCommitRequest(
        ImportSourceType sourceType,
        @Size(max = 50, message = "Maximum 50 columns per import")
        List<@Valid CommitColumnItem> columns,
        @NotEmpty(message = "At least one task is required to commit import")
        @Size(max = 500, message = "Maximum 500 tasks per import")
        List<@Valid CommitTaskItem> tasks
) {
    public record CommitColumnItem(
            @NotBlank(message = "Column name is required")
            @Size(max = 80, message = "Column name must not exceed 80 characters")
            String name,
            Integer wipLimit,
            Boolean isDoneColumn
    ) {
    }

    public record CommitTaskItem(
            @NotBlank(message = "Task title is required")
            @Size(max = 255, message = "Task title must not exceed 255 characters")
            String title,
            @NotBlank(message = "Column name is required")
            @Size(max = 80, message = "Column name must not exceed 80 characters")
            String columnName,
            @Size(max = 20000, message = "Description is too long")
            String description,
            TaskPriority priority,
            Instant dueDate,
            BigDecimal estimateHours,
            @Size(max = 60, message = "Assignee username is too long")
            String assigneeUsername,
            @Size(max = 50, message = "Maximum 50 subtasks per task")
            List<@Valid ImportSubtaskItem> subtasks
    ) {
    }
}
