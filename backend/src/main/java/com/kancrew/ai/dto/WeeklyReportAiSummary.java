package com.kancrew.ai.dto;

import java.util.List;

public record WeeklyReportAiSummary(
        String executiveSummary,
        List<String> bottlenecks,
        List<String> lateAlerts,
        List<String> nextWeekFocus
) {
}
