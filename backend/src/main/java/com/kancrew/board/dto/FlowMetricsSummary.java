package com.kancrew.board.dto;

public record FlowMetricsSummary(
        int totalTasks,
        int completedTasks,
        int activeWipTasks,
        int blockedTasks,
        int overdueTasks,
        double avgCycleTimeDays,
        double avgWipAgeDays,
        String bottleneckColumnName
) {
}
