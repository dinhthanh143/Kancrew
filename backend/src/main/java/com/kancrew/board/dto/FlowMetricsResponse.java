package com.kancrew.board.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record FlowMetricsResponse(
        UUID projectId,
        LocalDate fromDate,
        LocalDate toDate,
        FlowMetricsSummary summary,
        List<WeeklyThroughputPoint> weeklyThroughput,
        List<ColumnCycleTimePoint> columnCycleTimes,
        List<WipAgingBucket> wipAging,
        List<AgingWipTaskItem> oldestWipTasks
) {
}
