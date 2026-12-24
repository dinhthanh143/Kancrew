package com.kancrew.ai.dto;

public record WeeklyReportDeterministicMetrics(
        int totalTasks,
        int completedThisWeek,
        int onTimeRate,
        int overdueCount,
        int blockedCount,
        double avgCycleTimeDays
) {
}
