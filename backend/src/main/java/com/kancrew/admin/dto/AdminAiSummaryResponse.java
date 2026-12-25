package com.kancrew.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminAiSummaryResponse(
        long totalRequests,
        long totalTokens,
        BigDecimal totalEstimatedCostUsd,
        long failureOrFallbackCount,
        double errorRatePercent,
        List<DailyAiStat> dailyStats,
        List<ProjectAiStat> topProjects
) {
    public record DailyAiStat(
            LocalDate date,
            long requests,
            long tokens,
            BigDecimal costUsd,
            long errorCount
    ) {
    }

    public record ProjectAiStat(
            UUID projectId,
            String projectName,
            long requests,
            long tokens,
            BigDecimal costUsd,
            long errorCount
    ) {
    }
}
