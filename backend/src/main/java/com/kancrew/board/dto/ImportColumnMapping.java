package com.kancrew.board.dto;

public record ImportColumnMapping(
        String titleColumn,
        String columnColumn,
        String descriptionColumn,
        String priorityColumn,
        String dueDateColumn,
        String estimateHoursColumn,
        String assigneeColumn
) {
}
