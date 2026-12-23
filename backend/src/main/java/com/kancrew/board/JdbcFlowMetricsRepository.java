package com.kancrew.board;

import com.kancrew.board.dto.AgingWipTaskItem;
import com.kancrew.board.dto.ColumnCycleTimePoint;
import com.kancrew.board.dto.FlowMetricsSummary;
import com.kancrew.board.dto.WeeklyThroughputPoint;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public class JdbcFlowMetricsRepository implements FlowMetricsRepository {

    static final String SUMMARY_SQL = """
            SELECT
                COUNT(t.id)::int AS total_tasks,
                COUNT(t.id) FILTER (WHERE t.completed_at IS NOT NULL OR COALESCE(c.is_done_column, FALSE))::int AS completed_tasks,
                COUNT(t.id) FILTER (WHERE t.completed_at IS NULL AND NOT COALESCE(c.is_done_column, FALSE))::int AS active_wip_tasks,
                COUNT(t.id) FILTER (WHERE t.is_blocked = TRUE AND t.completed_at IS NULL AND NOT COALESCE(c.is_done_column, FALSE))::int AS blocked_tasks,
                COUNT(t.id) FILTER (WHERE t.due_date IS NOT NULL AND t.due_date < CAST(:asOfTs AS timestamptz) AND t.completed_at IS NULL AND NOT COALESCE(c.is_done_column, FALSE))::int AS overdue_tasks,
                COALESCE(
                    ROUND(
                        AVG(GREATEST(0.0, EXTRACT(EPOCH FROM (t.completed_at - t.created_at)) / 86400.0))
                        FILTER (WHERE t.completed_at IS NOT NULL)::numeric,
                        1
                    ),
                    0.0
                ) AS avg_cycle_time_days,
                COALESCE(
                    ROUND(
                        AVG(GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.moved_to_column_at)) / 86400.0))
                        FILTER (WHERE t.completed_at IS NULL AND NOT COALESCE(c.is_done_column, FALSE))::numeric,
                        1
                    ),
                    0.0
                ) AS avg_wip_age_days
            FROM tasks t
            LEFT JOIN columns c ON c.id = t.column_id
            WHERE t.project_id = :projectId
            """;

    static final String WEEKLY_THROUGHPUT_SQL = """
            WITH bounds AS (
                SELECT
                    date_trunc('week', CAST(:fromTs AS timestamptz) AT TIME ZONE 'UTC') AS start_week,
                    date_trunc('week', CAST(:toTs AS timestamptz) AT TIME ZONE 'UTC') AS end_week
            ),
            weeks AS (
                SELECT generate_series(bounds.start_week, bounds.end_week, INTERVAL '1 week') AS week_start
                FROM bounds
            ),
            created_counts AS (
                SELECT
                    date_trunc('week', t.created_at AT TIME ZONE 'UTC') AS week_start,
                    COUNT(*)::int AS created_count
                FROM tasks t
                WHERE t.project_id = :projectId
                  AND t.created_at >= CAST(:fromTs AS timestamptz)
                  AND t.created_at <= CAST(:toTs AS timestamptz)
                GROUP BY 1
            ),
            completed_counts AS (
                SELECT
                    date_trunc('week', t.completed_at AT TIME ZONE 'UTC') AS week_start,
                    COUNT(*)::int AS completed_count
                FROM tasks t
                WHERE t.project_id = :projectId
                  AND t.completed_at IS NOT NULL
                  AND t.completed_at >= CAST(:fromTs AS timestamptz)
                  AND t.completed_at <= CAST(:toTs AS timestamptz)
                GROUP BY 1
            )
            SELECT
                to_char(w.week_start, 'YYYY-MM-DD') AS week_start,
                to_char(w.week_start, 'DD/MM') AS week_label,
                COALESCE(comp.completed_count, 0)::int AS completed_count,
                COALESCE(cr.created_count, 0)::int AS created_count
            FROM weeks w
            LEFT JOIN completed_counts comp ON comp.week_start = w.week_start
            LEFT JOIN created_counts cr ON cr.week_start = w.week_start
            ORDER BY w.week_start ASC
            """;

    static final String COLUMN_CYCLE_TIME_SQL = """
            SELECT
                c.id AS column_id,
                c.name AS column_name,
                c.position AS column_position,
                c.wip_limit AS wip_limit,
                c.is_done_column AS is_done_column,
                COUNT(t.id)::int AS task_count,
                COALESCE(
                    ROUND(
                        AVG(
                            CASE
                                WHEN c.is_done_column THEN
                                    GREATEST(0.0, EXTRACT(EPOCH FROM (COALESCE(t.completed_at, CAST(:asOfTs AS timestamptz)) - t.moved_to_column_at)) / 86400.0)
                                ELSE
                                    GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.moved_to_column_at)) / 86400.0)
                            END
                        )::numeric,
                        1
                    ),
                    0.0
                ) AS avg_days,
                COALESCE(
                    ROUND(
                        MAX(
                            CASE
                                WHEN c.is_done_column THEN
                                    GREATEST(0.0, EXTRACT(EPOCH FROM (COALESCE(t.completed_at, CAST(:asOfTs AS timestamptz)) - t.moved_to_column_at)) / 86400.0)
                                ELSE
                                    GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.moved_to_column_at)) / 86400.0)
                            END
                        )::numeric,
                        1
                    ),
                    0.0
                ) AS max_days
            FROM columns c
            LEFT JOIN tasks t
                ON t.column_id = c.id
               AND t.project_id = :projectId
            WHERE c.project_id = :projectId
            GROUP BY c.id, c.name, c.position, c.wip_limit, c.is_done_column
            ORDER BY c.position ASC
            """;

    static final String WIP_AGING_BUCKETS_SQL = """
            WITH active_wip AS (
                SELECT
                    t.id,
                    GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.moved_to_column_at)) / 86400.0) AS age_days
                FROM tasks t
                JOIN columns c ON c.id = t.column_id
                WHERE t.project_id = :projectId
                  AND c.is_done_column = FALSE
                  AND t.completed_at IS NULL
            ),
            bucketed AS (
                SELECT
                    CASE
                        WHEN age_days <= 3.0 THEN '0-3d'
                        WHEN age_days <= 7.0 THEN '4-7d'
                        ELSE '>7d'
                    END AS bucket
                FROM active_wip
            )
            SELECT
                b.bucket,
                b.label,
                b.sort_order,
                COUNT(bk.bucket)::int AS task_count
            FROM (
                VALUES
                    ('0-3d', '0–3 ngày (Bình thường)', 1),
                    ('4-7d', '4–7 ngày (Cảnh báo)', 2),
                    ('>7d', 'Trên 7 ngày (Tắc nghẽn)', 3)
            ) AS b(bucket, label, sort_order)
            LEFT JOIN bucketed bk ON bk.bucket = b.bucket
            GROUP BY b.bucket, b.label, b.sort_order
            ORDER BY b.sort_order ASC
            """;

    static final String OLDEST_WIP_TASKS_SQL = """
            SELECT
                t.id AS task_id,
                t.task_key,
                t.title,
                c.id AS column_id,
                c.name AS column_name,
                u.username AS assignee_username,
                t.priority,
                t.is_blocked,
                ROUND(GREATEST(0.0, EXTRACT(EPOCH FROM (CAST(:asOfTs AS timestamptz) - t.moved_to_column_at)) / 86400.0)::numeric, 1) AS age_days
            FROM tasks t
            JOIN columns c ON c.id = t.column_id
            LEFT JOIN users u ON u.id = t.assignee_id
            WHERE t.project_id = :projectId
              AND c.is_done_column = FALSE
              AND t.completed_at IS NULL
            ORDER BY t.moved_to_column_at ASC
            LIMIT :limit
            """;

    static final RowMapper<FlowMetricsSummary> SUMMARY_ROW_MAPPER = (rs, rowNum) -> new FlowMetricsSummary(
            rs.getInt("total_tasks"),
            rs.getInt("completed_tasks"),
            rs.getInt("active_wip_tasks"),
            rs.getInt("blocked_tasks"),
            rs.getInt("overdue_tasks"),
            toDouble(rs.getBigDecimal("avg_cycle_time_days")),
            toDouble(rs.getBigDecimal("avg_wip_age_days")),
            null
    );

    static final RowMapper<WeeklyThroughputPoint> WEEKLY_THROUGHPUT_ROW_MAPPER = (rs, rowNum) -> new WeeklyThroughputPoint(
            rs.getString("week_start"),
            rs.getString("week_label"),
            rs.getInt("completed_count"),
            rs.getInt("created_count")
    );

    static final RowMapper<ColumnCycleTimePoint> COLUMN_CYCLE_TIME_ROW_MAPPER = (rs, rowNum) -> new ColumnCycleTimePoint(
            rs.getObject("column_id", UUID.class),
            rs.getString("column_name"),
            rs.getInt("column_position"),
            rs.getObject("wip_limit", Integer.class),
            rs.getBoolean("is_done_column"),
            rs.getInt("task_count"),
            toDouble(rs.getBigDecimal("avg_days")),
            toDouble(rs.getBigDecimal("max_days"))
    );

    static final RowMapper<WipAgingBucketCount> WIP_AGING_BUCKET_ROW_MAPPER = (rs, rowNum) -> new WipAgingBucketCount(
            rs.getString("bucket"),
            rs.getString("label"),
            rs.getInt("task_count")
    );

    static final RowMapper<AgingWipTaskItem> OLDEST_WIP_TASK_ROW_MAPPER = (rs, rowNum) -> new AgingWipTaskItem(
            rs.getObject("task_id", UUID.class),
            rs.getString("task_key"),
            rs.getString("title"),
            rs.getObject("column_id", UUID.class),
            rs.getString("column_name"),
            rs.getString("assignee_username"),
            parsePriority(rs, "priority"),
            rs.getBoolean("is_blocked"),
            toDouble(rs.getBigDecimal("age_days"))
    );

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcFlowMetricsRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public FlowMetricsSummary fetchSummary(UUID projectId, Instant asOfTs) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("asOfTs", Timestamp.from(asOfTs));

        List<FlowMetricsSummary> rows = jdbcTemplate.query(SUMMARY_SQL, params, SUMMARY_ROW_MAPPER);
        if (rows.isEmpty()) {
            return new FlowMetricsSummary(0, 0, 0, 0, 0, 0.0, 0.0, null);
        }
        return rows.get(0);
    }

    @Override
    public List<WeeklyThroughputPoint> fetchWeeklyThroughput(UUID projectId, Instant fromTs, Instant toTs) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("fromTs", Timestamp.from(fromTs))
                .addValue("toTs", Timestamp.from(toTs));

        return jdbcTemplate.query(WEEKLY_THROUGHPUT_SQL, params, WEEKLY_THROUGHPUT_ROW_MAPPER);
    }

    @Override
    public List<ColumnCycleTimePoint> fetchColumnCycleTimes(UUID projectId, Instant asOfTs) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("asOfTs", Timestamp.from(asOfTs));

        return jdbcTemplate.query(COLUMN_CYCLE_TIME_SQL, params, COLUMN_CYCLE_TIME_ROW_MAPPER);
    }

    @Override
    public List<WipAgingBucketCount> fetchWipAgingCounts(UUID projectId, Instant asOfTs) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("asOfTs", Timestamp.from(asOfTs));

        return jdbcTemplate.query(WIP_AGING_BUCKETS_SQL, params, WIP_AGING_BUCKET_ROW_MAPPER);
    }

    @Override
    public List<AgingWipTaskItem> fetchOldestWipTasks(UUID projectId, Instant asOfTs, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("projectId", projectId)
                .addValue("asOfTs", Timestamp.from(asOfTs))
                .addValue("limit", Math.max(1, limit));

        return jdbcTemplate.query(OLDEST_WIP_TASKS_SQL, params, OLDEST_WIP_TASK_ROW_MAPPER);
    }

    private static double toDouble(BigDecimal value) {
        return value != null ? value.doubleValue() : 0.0;
    }

    private static TaskPriority parsePriority(ResultSet rs, String column) throws SQLException {
        String raw = rs.getString(column);
        if (raw == null || raw.isBlank()) {
            return TaskPriority.MEDIUM;
        }
        try {
            return TaskPriority.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return TaskPriority.MEDIUM;
        }
    }
}
