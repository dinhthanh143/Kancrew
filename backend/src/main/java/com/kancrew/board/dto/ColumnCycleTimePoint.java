package com.kancrew.board.dto;

import java.util.UUID;

public record ColumnCycleTimePoint(
        UUID columnId,
        String columnName,
        int position,
        Integer wipLimit,
        boolean doneColumn,
        int taskCount,
        double avgDays,
        double maxDays
) {
}
