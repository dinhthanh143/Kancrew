package com.kancrew.ai;

import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public class JdbcWeeklyReportMetricsRepository implements WeeklyReportMetricsRepository {

    static final String METRICS_SQL = """
            SELECT
                COUNT(t.id)::int AS total_tasks,
                COUNT(t.id) FILTER (
                    WHERE t.completed_at IS NOT NULL
                      AND t.completed_at >= CAST(:periodStartTs AS timestamptz)
                      AND t.completed_at <= CAST(:periodEndTs AS timestamptz)
                )::int AS completed_this_week,
                CASE
                    WHEN (
                        COUNT(t.id) FILTER (WHERE t.completed_at IS NOT NULL)
                        + COUNT(t.id) FILTER (WHERE t.due_date IS NOT NULL AND t.due_date < CAST(:asOfTs AS timestamptz) AND t.completed_at IS NULL AND NOT COALESCE(c.is_done_column, FALSE))
                    ) = 0 THEN 100
                    ELSE ROUND(
                        (
                            100.0 * COUNT(t.id) FILTER (
                                WHERE t.completed_at IS NOT NULL
                                  AND (t.due_date IS NULL OR t.completed_at <= t.due_date)
                            )
                        ) / GREATEST(
                            1,
                            COUNT(t.id) FILTER (WHERE t.completed_at IS NOT NULL)
                            + COUNT(t.id) FILTER (WHERE t.due_date IS NOT NULL AND t.due_date < CAST(:asOfTs AS timestamptz) AND t.completed_at IS NULL AND NOT COALESCE(c.is_done_column, FALSE))
                        )
                    )::int
                END AS on_time_rate,
                COUNT(t.id) FILTER (
                    WHERE t.due_date IS NOT NULL
                      AND t.due_date < CAST(:asOfTs AS timestamptz)
                      AND t.completed_at IS NULL
                      AND NOT COALESCE(c.is_done_column, FALSE)
                )::int AS overdue_count,
                COUNT(t.id) FILTER (
                    WHERE t.is_blocked = TRUE
                      AND t.completed_at IS NULL
                      AND NOT COALESCE(c.is_done_column, FALSE)
                )::int AS blocked_count,
                COALESCE(
                    ROUND(
                        AVG(GREATEST(0.0, EXTRACT(EPOCH FROM (t.completed_at - t.created_at)) / 86400.0))
                        FILTER (WHERE t.completed_at IS NOT NULL)::numeric,
                        1
                    ),
                    0.0
                ) AS avg_cycle_time_days
            FROM tasks t
            LEFT JOIN columns c ON c.id = t.column_id
            WHERE t.project_id = :projectId
            """;

    static final String LATE_TASKS_SQL = """
            SELECT
                t.task_key,
                t.title,
                c.name AS column_name,
                u.username AS assignee_username,
                t.is_blocked,
                t.blocked_reason,
                ROUND(GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.due_date)) / 86400.0)::numeric, 1) AS days_value
            FROM tasks t
            JOIN columns c ON c.id = t.column_id
            LEFT JOIN users u ON u.id = t.assignee_id
            WHERE t.project_id = :projectId
              AND t.due_date IS NOT NULL
              AND t.due_date < CAST(:asOfTs AS timestamptz)
              AND t.completed_at IS NULL
              AND c.is_done_column = FALSE
            ORDER BY t.due_date ASC
            LIMIT 15
            """;

    static final String BLOCKED_OR_AGING_TASKS_SQL = """
            SELECT
                t.task_key,
                t.title,
                c.name AS column_name,
                u.username AS assignee_username,
                t.is_blocked,
                t.blocked_reason,
                ROUND(GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.moved_to_column_at)) / 86400.0)::numeric, 1) AS days_value
            FROM tasks t
            JOIN columns c ON c.id = t.column_id
            LEFT JOIN users u ON u.id = t.assignee_id
            WHERE t.project_id = :projectId
              AND t.completed_at IS NULL
              AND c.is_done_column = FALSE
              AND (
                  t.is_blocked = TRUE
                  OR t.moved_to_column_at < (CAST(:asOfTs AS timestamptz) - INTERVAL '3 days')
              )
            ORDER BY t.is_blocked DESC, t.moved_to_column_at ASC
            LIMIT 15
            """;

    static final String WIP_EXCEEDED_SQL = """
            SELECT
                c.name AS column_name,
                COUNT(t.id)::int AS current_count,
                c.wip_limit
            FROM columns c
            LEFT JOIN tasks t ON t.column_id = c.id AND t.project_id = :projectId
            WHERE c.project_id = :projectId
              AND c.wip_limit IS NOT NULL
            GROUP BY c.id, c.name, c.wip_limit, c.position
            HAVING COUNT(t.id) > c.wip_limit
            ORDER BY c.position ASC
            """;

    static final RowMapper<WeeklyReportDeterministicMetrics> METRICS_ROW_MAPPER = (rs, rowNum) ->
            new WeeklyReportDeterministicMetrics(
                    rs.getInt("total_tasks"),
                    rs.getInt("completed_this_week"),
                    rs.getInt("on_time_rate"),
                    rs.getInt("overdue_count"),
                    rs.getInt("blocked_count"),
                    toDouble(rs.getBigDecimal("avg_cycle_time_days"))
            );

    static final RowMapper<TaskHighlightRow> TASK_HIGHLIGHT_ROW_MAPPER = (rs, rowNum) ->
            new TaskHighlightRow(
                    rs.getString("task_key"),
                    rs.getString("title"),
                    rs.getString("column_name"),
                    rs.getString("assignee_username"),
                    rs.getBoolean("is_blocked"),
                    rs.getString("blocked_reason"),
                    toDouble(rs.getBigDecimal("days_value"))
            );

    static final RowMapper<WipExceededColumnRow> WIP_EXCEEDED_ROW_MAPPER = (rs, rowNum) ->
            new WipExceededColumnRow(
                    rs.getString("column_name"),
                    rs.getInt("current_count"),
                    rs.getInt("wip_limit")
            );

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcWeeklyReportMetricsRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public WeeklyReportSnapshotContext collectSnapshot(
            UUID projectId,
            Instant periodStartTs,
            Instant periodEndTs,
            Instant asOfTs
    ) {
        MapSqlParameterSource metricsParams = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("periodStartTs", Timestamp.from(periodStartTs))
                .addValue("periodEndTs", Timestamp.from(periodEndTs))
                .addValue("asOfTs", Timestamp.from(asOfTs));

        List<WeeklyReportDeterministicMetrics> metricRows = jdbcTemplate.query(
                METRICS_SQL, metricsParams, METRICS_ROW_MAPPER
        );
        WeeklyReportDeterministicMetrics metrics = metricRows.isEmpty()
                ? new WeeklyReportDeterministicMetrics(0, 0, 100, 0, 0, 0.0)
                : metricRows.get(0);

        MapSqlParameterSource contextParams = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("asOfTs", Timestamp.from(asOfTs));

        List<TaskHighlightRow> lateTasks = jdbcTemplate.query(LATE_TASKS_SQL, contextParams, TASK_HIGHLIGHT_ROW_MAPPER);
        List<TaskHighlightRow> blockedOrAging = jdbcTemplate.query(
                BLOCKED_OR_AGING_TASKS_SQL, contextParams, TASK_HIGHLIGHT_ROW_MAPPER
        );
        List<WipExceededColumnRow> wipExceeded = jdbcTemplate.query(
                WIP_EXCEEDED_SQL, new MapSqlParameterSource("projectId", projectId), WIP_EXCEEDED_ROW_MAPPER
        );

        return new WeeklyReportSnapshotContext(metrics, lateTasks, blockedOrAging, wipExceeded);
    }

    private static double toDouble(BigDecimal val) {
        return val != null ? val.doubleValue() : 0.0;
    }
}
