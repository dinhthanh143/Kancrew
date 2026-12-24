package com.kancrew.ai.dto;

import com.kancrew.ai.WeeklyReportTriggerType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record WeeklyReportResponse(
        UUID id,
        UUID projectId,
        LocalDate periodStart,
        LocalDate periodEnd,
        WeeklyReportTriggerType triggerType,
        String triggeredByUsername,
        Instant createdAt,
        WeeklyReportDeterministicMetrics deterministicMetrics,
        WeeklyReportAiSummary aiSummary,
        boolean usedFallback,
        String fallbackReason,
        long cooldownRemainingSeconds
) {
}
