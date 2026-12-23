package com.kancrew.board;

import com.kancrew.board.FlowMetricsRepository.WipAgingBucketCount;
import com.kancrew.board.dto.AgingWipTaskItem;
import com.kancrew.board.dto.ColumnCycleTimePoint;
import com.kancrew.board.dto.FlowMetricsSummary;
import com.kancrew.board.dto.WeeklyThroughputPoint;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JdbcFlowMetricsRepositoryTest {

    @Mock private NamedParameterJdbcTemplate jdbcTemplate;

    @Test
    @SuppressWarnings("unchecked")
    void executesParameterizedPostgresQueriesForAllFlowMetrics() {
        JdbcFlowMetricsRepository repo = new JdbcFlowMetricsRepository(jdbcTemplate);
        UUID projectId = UUID.randomUUID();
        Instant fromTs = Instant.parse("2026-11-01T00:00:00Z");
        Instant toTs = Instant.parse("2026-12-24T23:59:59Z");
        Instant asOfTs = Instant.parse("2026-12-24T05:00:00Z");

        when(jdbcTemplate.query(any(String.class), any(MapSqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of());

        FlowMetricsSummary emptySummary = repo.fetchSummary(projectId, asOfTs);
        assertThat(emptySummary.totalTasks()).isZero();

        repo.fetchWeeklyThroughput(projectId, fromTs, toTs);
        repo.fetchColumnCycleTimes(projectId, asOfTs);
        repo.fetchWipAgingCounts(projectId, asOfTs);
        repo.fetchOldestWipTasks(projectId, asOfTs, 0);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> paramsCaptor = ArgumentCaptor.forClass(MapSqlParameterSource.class);

        verify(jdbcTemplate, org.mockito.Mockito.times(5))
                .query(sqlCaptor.capture(), paramsCaptor.capture(), any(RowMapper.class));

        List<String> queries = sqlCaptor.getAllValues();
        assertThat(queries.get(0)).contains("FILTER (WHERE t.completed_at IS NOT NULL");
        assertThat(queries.get(1)).contains("generate_series(").contains("date_trunc('week'");
        assertThat(queries.get(2)).contains("FROM columns c").contains("moved_to_column_at");
        assertThat(queries.get(3)).contains("0-3d").contains("4-7d").contains(">7d");
        assertThat(queries.get(4)).contains("LIMIT :limit").contains("is_done_column = FALSE");

        List<MapSqlParameterSource> boundParams = paramsCaptor.getAllValues();
        assertThat(boundParams.get(1).getValue("projectId")).isEqualTo(projectId);
        assertThat(boundParams.get(1).getValue("fromTs")).isEqualTo(Timestamp.from(fromTs));
        assertThat(boundParams.get(1).getValue("toTs")).isEqualTo(Timestamp.from(toTs));
        assertThat(boundParams.get(4).getValue("limit")).isEqualTo(1);
    }

    @Test
    void mapsSqlResultSetsIncludingNullableColumnsCleanly() throws SQLException {
        ResultSet summaryRs = mock(ResultSet.class);
        when(summaryRs.getInt("total_tasks")).thenReturn(9);
        when(summaryRs.getInt("completed_tasks")).thenReturn(1);
        when(summaryRs.getInt("active_wip_tasks")).thenReturn(8);
        when(summaryRs.getInt("blocked_tasks")).thenReturn(1);
        when(summaryRs.getInt("overdue_tasks")).thenReturn(2);
        when(summaryRs.getBigDecimal("avg_cycle_time_days")).thenReturn(new BigDecimal("3.2"));
        when(summaryRs.getBigDecimal("avg_wip_age_days")).thenReturn(new BigDecimal("3.4"));

        FlowMetricsSummary summary = JdbcFlowMetricsRepository.SUMMARY_ROW_MAPPER.mapRow(summaryRs, 0);
        assertThat(summary).isNotNull();
        assertThat(summary.totalTasks()).isEqualTo(9);
        assertThat(summary.avgCycleTimeDays()).isEqualTo(3.2);

        ResultSet tpRs = mock(ResultSet.class);
        when(tpRs.getString("week_start")).thenReturn("2026-12-21");
        when(tpRs.getString("week_label")).thenReturn("21/12");
        when(tpRs.getInt("completed_count")).thenReturn(4);
        when(tpRs.getInt("created_count")).thenReturn(6);

        WeeklyThroughputPoint tp = JdbcFlowMetricsRepository.WEEKLY_THROUGHPUT_ROW_MAPPER.mapRow(tpRs, 0);
        assertThat(tp).isEqualTo(new WeeklyThroughputPoint("2026-12-21", "21/12", 4, 6));

        UUID colId = UUID.randomUUID();
        ResultSet colRs = mock(ResultSet.class);
        when(colRs.getObject("column_id", UUID.class)).thenReturn(colId);
        when(colRs.getString("column_name")).thenReturn("Doing");
        when(colRs.getInt("column_position")).thenReturn(2);
        when(colRs.getObject("wip_limit", Integer.class)).thenReturn(3);
        when(colRs.getBoolean("is_done_column")).thenReturn(false);
        when(colRs.getInt("task_count")).thenReturn(4);
        when(colRs.getBigDecimal("avg_days")).thenReturn(new BigDecimal("4.0"));
        when(colRs.getBigDecimal("max_days")).thenReturn(null);

        ColumnCycleTimePoint col = JdbcFlowMetricsRepository.COLUMN_CYCLE_TIME_ROW_MAPPER.mapRow(colRs, 0);
        assertThat(col).isEqualTo(new ColumnCycleTimePoint(colId, "Doing", 2, 3, false, 4, 4.0, 0.0));

        ResultSet bucketRs = mock(ResultSet.class);
        when(bucketRs.getString("bucket")).thenReturn(">7d");
        when(bucketRs.getString("label")).thenReturn("Trên 7 ngày (Tắc nghẽn)");
        when(bucketRs.getInt("task_count")).thenReturn(2);

        WipAgingBucketCount bucket = JdbcFlowMetricsRepository.WIP_AGING_BUCKET_ROW_MAPPER.mapRow(bucketRs, 0);
        assertThat(bucket).isEqualTo(new WipAgingBucketCount(">7d", "Trên 7 ngày (Tắc nghẽn)", 2));

        UUID taskId = UUID.randomUUID();
        ResultSet agingRs = mock(ResultSet.class);
        when(agingRs.getObject("task_id", UUID.class)).thenReturn(taskId);
        when(agingRs.getString("task_key")).thenReturn("KC-04");
        when(agingRs.getString("title")).thenReturn("Fix WIP");
        when(agingRs.getObject("column_id", UUID.class)).thenReturn(colId);
        when(agingRs.getString("column_name")).thenReturn("Doing");
        when(agingRs.getString("assignee_username")).thenReturn(null);
        when(agingRs.getString("priority")).thenReturn("URGENT");
        when(agingRs.getBoolean("is_blocked")).thenReturn(true);
        when(agingRs.getBigDecimal("age_days")).thenReturn(new BigDecimal("8.0"));

        AgingWipTaskItem agingItem = JdbcFlowMetricsRepository.OLDEST_WIP_TASK_ROW_MAPPER.mapRow(agingRs, 0);
        assertThat(agingItem).isEqualTo(new AgingWipTaskItem(
                taskId, "KC-04", "Fix WIP", colId, "Doing", null, TaskPriority.URGENT, true, 8.0
        ));
    }
}
