package com.kancrew.board.dto;

public record ImportPreviewColumn(
        String name,
        boolean existsInProject,
        boolean doneColumn,
        int taskCount
) {
}
