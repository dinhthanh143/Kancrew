package com.kancrew.board.dto;

import java.util.List;
import java.util.UUID;

public record ImportCommitResponse(
        UUID projectId,
        ImportSourceType sourceType,
        int columnsCreated,
        int tasksCreated,
        int subtasksCreated,
        List<String> createdTaskKeys,
        List<ColumnResponse> columns,
        List<TaskResponse> tasks
) {
}
