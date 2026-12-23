package com.kancrew.board;

import com.kancrew.board.dto.AgingWipTaskItem;
import com.kancrew.board.dto.ColumnCycleTimePoint;
import com.kancrew.board.dto.FlowMetricsSummary;
import com.kancrew.board.dto.WeeklyThroughputPoint;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface FlowMetricsRepository {

    FlowMetricsSummary fetchSummary(UUID projectId, Instant asOfTs);

    List<WeeklyThroughputPoint> fetchWeeklyThroughput(UUID projectId, Instant fromTs, Instant toTs);

    List<ColumnCycleTimePoint> fetchColumnCycleTimes(UUID projectId, Instant asOfTs);

    List<WipAgingBucketCount> fetchWipAgingCounts(UUID projectId, Instant asOfTs);

    List<AgingWipTaskItem> fetchOldestWipTasks(UUID projectId, Instant asOfTs, int limit);

    record WipAgingBucketCount(String bucket, String label, int count) {
    }
}
