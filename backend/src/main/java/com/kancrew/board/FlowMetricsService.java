package com.kancrew.board;

import com.kancrew.board.FlowMetricsRepository.WipAgingBucketCount;
import com.kancrew.board.dto.AgingWipTaskItem;
import com.kancrew.board.dto.ColumnCycleTimePoint;
import com.kancrew.board.dto.FlowMetricsResponse;
import com.kancrew.board.dto.FlowMetricsSummary;
import com.kancrew.board.dto.WeeklyThroughputPoint;
import com.kancrew.board.dto.WipAgingBucket;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.ProjectRepository;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class FlowMetricsService {

    static final int DEFAULT_WEEKS = 8;
    static final int MIN_WEEKS = 1;
    static final int MAX_WEEKS = 52;
    static final long MAX_RANGE_DAYS = 366;
    static final int OLDEST_WIP_LIMIT = 10;

    private final FlowMetricsRepository flowMetricsRepository;
    private final ProjectRepository projectRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final Clock clock;

    @Autowired
    public FlowMetricsService(
            FlowMetricsRepository flowMetricsRepository,
            ProjectRepository projectRepository,
            ProjectAccessGuard projectAccessGuard
    ) {
        this(flowMetricsRepository, projectRepository, projectAccessGuard, Clock.systemUTC());
    }

    FlowMetricsService(
            FlowMetricsRepository flowMetricsRepository,
            ProjectRepository projectRepository,
            ProjectAccessGuard projectAccessGuard,
            Clock clock
    ) {
        this.flowMetricsRepository = flowMetricsRepository;
        this.projectRepository = projectRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public FlowMetricsResponse getProjectFlowMetrics(
            UUID projectId,
            LocalDate from,
            LocalDate to,
            Integer weeks
    ) {
        projectAccessGuard.requireViewer(projectId);

        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found");
        }

        int resolvedWeeks = resolveWeeks(weeks);
        LocalDate todayUtc = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        LocalDate resolvedTo = (to != null) ? to : todayUtc;
        LocalDate resolvedFrom = (from != null) ? from : resolvedTo.minusWeeks(resolvedWeeks - 1L);

        validateDateRange(resolvedFrom, resolvedTo);

        Instant nowTs = clock.instant();
        Instant fromTs = resolvedFrom.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toEndOfDay = resolvedTo.atTime(LocalTime.MAX).atZone(ZoneOffset.UTC).toInstant();
        Instant effectiveToTs = (to != null && toEndOfDay.isBefore(nowTs)) ? toEndOfDay : nowTs;
        Instant asOfTs = (to != null && toEndOfDay.isBefore(nowTs)) ? toEndOfDay : nowTs;

        FlowMetricsSummary rawSummary = flowMetricsRepository.fetchSummary(projectId, asOfTs);
        List<WeeklyThroughputPoint> weeklyThroughput =
                flowMetricsRepository.fetchWeeklyThroughput(projectId, fromTs, effectiveToTs);
        List<ColumnCycleTimePoint> columnCycleTimes =
                flowMetricsRepository.fetchColumnCycleTimes(projectId, asOfTs);
        List<WipAgingBucketCount> bucketCounts =
                flowMetricsRepository.fetchWipAgingCounts(projectId, asOfTs);
        List<AgingWipTaskItem> oldestWipTasks =
                flowMetricsRepository.fetchOldestWipTasks(projectId, asOfTs, OLDEST_WIP_LIMIT);

        List<WipAgingBucket> wipAging = computeBucketPercentages(bucketCounts);
        String bottleneckColumnName = detectBottleneckColumn(columnCycleTimes);

        FlowMetricsSummary enrichedSummary = new FlowMetricsSummary(
                rawSummary.totalTasks(),
                rawSummary.completedTasks(),
                rawSummary.activeWipTasks(),
                rawSummary.blockedTasks(),
                rawSummary.overdueTasks(),
                rawSummary.avgCycleTimeDays(),
                rawSummary.avgWipAgeDays(),
                bottleneckColumnName
        );

        return new FlowMetricsResponse(
                projectId,
                resolvedFrom,
                resolvedTo,
                enrichedSummary,
                weeklyThroughput,
                columnCycleTimes,
                wipAging,
                oldestWipTasks
        );
    }

    private int resolveWeeks(Integer weeks) {
        if (weeks == null) {
            return DEFAULT_WEEKS;
        }
        if (weeks < MIN_WEEKS || weeks > MAX_WEEKS) {
            throw new BadRequestException(
                    "INVALID_WEEKS_RANGE",
                    "Weeks must be between " + MIN_WEEKS + " and " + MAX_WEEKS,
                    List.of(new FieldErrorDetail("weeks", "Weeks must be between 1 and 52", "Range"))
            );
        }
        return weeks;
    }

    private void validateDateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new BadRequestException(
                    "INVALID_DATE_RANGE",
                    "Start date must not be after end date",
                    List.of(new FieldErrorDetail("from", "Start date must be on or before end date", "DateOrder"))
            );
        }
        long spanDays = ChronoUnit.DAYS.between(from, to);
        if (spanDays > MAX_RANGE_DAYS) {
            throw new BadRequestException(
                    "INVALID_DATE_RANGE",
                    "Date range cannot exceed " + MAX_RANGE_DAYS + " days",
                    List.of(new FieldErrorDetail("to", "Date range cannot exceed 366 days", "MaxRange"))
            );
        }
    }

    private List<WipAgingBucket> computeBucketPercentages(List<WipAgingBucketCount> counts) {
        if (counts == null || counts.isEmpty()) {
            return List.of();
        }
        int totalActive = counts.stream().mapToInt(WipAgingBucketCount::count).sum();
        return counts.stream()
                .map(c -> {
                    double pct = totalActive > 0
                            ? Math.round((c.count() * 1000.0) / totalActive) / 10.0
                            : 0.0;
                    return new WipAgingBucket(c.bucket(), c.label(), c.count(), pct);
                })
                .toList();
    }

    private String detectBottleneckColumn(List<ColumnCycleTimePoint> columnCycleTimes) {
        if (columnCycleTimes == null || columnCycleTimes.isEmpty()) {
            return null;
        }
        return columnCycleTimes.stream()
                .filter(col -> !col.doneColumn() && col.taskCount() > 0 && col.avgDays() > 0.0)
                .max(Comparator.comparingDouble(ColumnCycleTimePoint::avgDays)
                        .thenComparingInt(ColumnCycleTimePoint::taskCount))
                .map(ColumnCycleTimePoint::columnName)
                .orElse(null);
    }
}
