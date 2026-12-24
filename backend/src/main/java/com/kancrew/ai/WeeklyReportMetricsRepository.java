package com.kancrew.ai;

import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface WeeklyReportMetricsRepository {

    WeeklyReportSnapshotContext collectSnapshot(UUID projectId, Instant periodStartTs, Instant periodEndTs, Instant asOfTs);

    record TaskHighlightRow(
            String taskKey,
            String title,
            String columnName,
            String assigneeUsername,
            boolean blocked,
            String blockedReason,
            double daysValue
    ) {
    }

    record WipExceededColumnRow(String columnName, int currentCount, int wipLimit) {
    }

    record WeeklyReportSnapshotContext(
            WeeklyReportDeterministicMetrics metrics,
            List<TaskHighlightRow> lateTasks,
            List<TaskHighlightRow> blockedOrAgingTasks,
            List<WipExceededColumnRow> wipExceededColumns
    ) {
    }
}
