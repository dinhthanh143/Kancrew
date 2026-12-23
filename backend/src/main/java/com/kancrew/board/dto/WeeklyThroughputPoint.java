package com.kancrew.board.dto;

public record WeeklyThroughputPoint(
        String weekStart,
        String week,
        int completed,
        int created
) {
}
