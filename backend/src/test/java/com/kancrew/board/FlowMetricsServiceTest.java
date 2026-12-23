package com.kancrew.board;

import com.kancrew.board.FlowMetricsRepository.WipAgingBucketCount;
import com.kancrew.board.dto.AgingWipTaskItem;
import com.kancrew.board.dto.ColumnCycleTimePoint;
import com.kancrew.board.dto.FlowMetricsResponse;
import com.kancrew.board.dto.FlowMetricsSummary;
import com.kancrew.board.dto.WeeklyThroughputPoint;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FlowMetricsServiceTest {

    @Mock private FlowMetricsRepository flowMetricsRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T05:00:00Z");
    private FlowMetricsService flowMetricsService;

    @BeforeEach
    void setUp() {
        flowMetricsService = new FlowMetricsService(
                flowMetricsRepository,
                projectRepository,
                projectAccessGuard,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void returnsFlowMetricsWithBottleneckDetectionAndWipAgingPercentages() {
        UUID projectId = UUID.randomUUID();
        UUID doingColId = UUID.randomUUID();
        UUID doneColId = UUID.randomUUID();

        when(projectAccessGuard.requireViewer(projectId)).thenReturn(member(projectId, ProjectRole.VIEWER));
        when(projectRepository.existsById(projectId)).thenReturn(true);

        when(flowMetricsRepository.fetchSummary(eq(projectId), any(Instant.class)))
                .thenReturn(new FlowMetricsSummary(10, 4, 6, 1, 2, 3.2, 4.1, null));

        when(flowMetricsRepository.fetchWeeklyThroughput(eq(projectId), any(Instant.class), any(Instant.class)))
                .thenReturn(List.of(
                        new WeeklyThroughputPoint("2026-12-14", "14/12", 2, 3),
                        new WeeklyThroughputPoint("2026-12-21", "21/12", 2, 1)
                ));

        when(flowMetricsRepository.fetchColumnCycleTimes(eq(projectId), any(Instant.class)))
                .thenReturn(List.of(
                        new ColumnCycleTimePoint(UUID.randomUUID(), "To Do", 0, 5, false, 2, 1.5, 2.0),
                        new ColumnCycleTimePoint(doingColId, "Doing", 1, 3, false, 4, 4.8, 8.2),
                        new ColumnCycleTimePoint(doneColId, "Done", 2, null, true, 4, 9.5, 12.0)
                ));

        when(flowMetricsRepository.fetchWipAgingCounts(eq(projectId), any(Instant.class)))
                .thenReturn(List.of(
                        new WipAgingBucketCount("0-3d", "0–3 ngày (Bình thường)", 3),
                        new WipAgingBucketCount("4-7d", "4–7 ngày (Cảnh báo)", 2),
                        new WipAgingBucketCount(">7d", "Trên 7 ngày (Tắc nghẽn)", 1)
                ));

        AgingWipTaskItem oldest = new AgingWipTaskItem(
                UUID.randomUUID(), "KC-04", "Last Owner Guard", doingColId, "Doing",
                "hoangnam", TaskPriority.URGENT, true, 8.2
        );
        when(flowMetricsRepository.fetchOldestWipTasks(eq(projectId), any(Instant.class), eq(10)))
                .thenReturn(List.of(oldest));

        FlowMetricsResponse response = flowMetricsService.getProjectFlowMetrics(projectId, null, null, null);

        assertThat(response.projectId()).isEqualTo(projectId);
        assertThat(response.toDate()).isEqualTo(LocalDate.of(2026, 12, 24));
        assertThat(response.fromDate()).isEqualTo(LocalDate.of(2026, 12, 24).minusWeeks(7));
        assertThat(response.summary().bottleneckColumnName()).isEqualTo("Doing");
        assertThat(response.weeklyThroughput()).hasSize(2);
        assertThat(response.columnCycleTimes()).hasSize(3);
        assertThat(response.wipAging()).hasSize(3);
        assertThat(response.wipAging().get(0).percentage()).isEqualTo(50.0);
        assertThat(response.wipAging().get(1).percentage()).isEqualTo(33.3);
        assertThat(response.wipAging().get(2).percentage()).isEqualTo(16.7);
        assertThat(response.oldestWipTasks()).containsExactly(oldest);
    }

    @Test
    void handlesEmptyProjectWithoutDivisionByZeroAndSupportsCustomWeeks() {
        UUID projectId = UUID.randomUUID();
        when(projectAccessGuard.requireViewer(projectId)).thenReturn(member(projectId, ProjectRole.OWNER));
        when(projectRepository.existsById(projectId)).thenReturn(true);

        when(flowMetricsRepository.fetchSummary(eq(projectId), any()))
                .thenReturn(new FlowMetricsSummary(0, 0, 0, 0, 0, 0.0, 0.0, null));
        when(flowMetricsRepository.fetchWeeklyThroughput(eq(projectId), any(), any()))
                .thenReturn(List.of());
        when(flowMetricsRepository.fetchColumnCycleTimes(eq(projectId), any()))
                .thenReturn(List.of(
                        new ColumnCycleTimePoint(UUID.randomUUID(), "Backlog", 0, null, false, 0, 0.0, 0.0)
                ));
        when(flowMetricsRepository.fetchWipAgingCounts(eq(projectId), any()))
                .thenReturn(List.of(
                        new WipAgingBucketCount("0-3d", "0–3 ngày (Bình thường)", 0),
                        new WipAgingBucketCount("4-7d", "4–7 ngày (Cảnh báo)", 0),
                        new WipAgingBucketCount(">7d", "Trên 7 ngày (Tắc nghẽn)", 0)
                ));
        when(flowMetricsRepository.fetchOldestWipTasks(eq(projectId), any(), eq(10)))
                .thenReturn(List.of());

        FlowMetricsResponse response = flowMetricsService.getProjectFlowMetrics(projectId, null, null, 4);

        assertThat(response.fromDate()).isEqualTo(LocalDate.of(2026, 12, 24).minusWeeks(3));
        assertThat(response.summary().bottleneckColumnName()).isNull();
        assertThat(response.wipAging()).allSatisfy(bucket -> assertThat(bucket.percentage()).isEqualTo(0.0));
    }

    @Test
    void validatesWeeksAndDateRangeAndEnforcesRbac() {
        UUID projectId = UUID.randomUUID();
        when(projectAccessGuard.requireViewer(projectId)).thenReturn(member(projectId, ProjectRole.MEMBER));
        when(projectRepository.existsById(projectId)).thenReturn(true);

        assertThatThrownBy(() -> flowMetricsService.getProjectFlowMetrics(projectId, null, null, 0))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_WEEKS_RANGE"));

        assertThatThrownBy(() -> flowMetricsService.getProjectFlowMetrics(projectId, null, null, 53))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_WEEKS_RANGE"));

        assertThatThrownBy(() -> flowMetricsService.getProjectFlowMetrics(
                projectId, LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 20), null
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_DATE_RANGE"));

        assertThatThrownBy(() -> flowMetricsService.getProjectFlowMetrics(
                projectId, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 24), null
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_DATE_RANGE"));

        UUID missingProjectId = UUID.randomUUID();
        when(projectAccessGuard.requireViewer(missingProjectId)).thenReturn(member(missingProjectId, ProjectRole.VIEWER));
        when(projectRepository.existsById(missingProjectId)).thenReturn(false);

        assertThatThrownBy(() -> flowMetricsService.getProjectFlowMetrics(missingProjectId, null, null, null))
                .isInstanceOf(ResourceNotFoundException.class);

        UUID forbiddenProjectId = UUID.randomUUID();
        when(projectAccessGuard.requireViewer(forbiddenProjectId))
                .thenThrow(new ForbiddenException("PROJECT_ACCESS_DENIED", "Forbidden"));

        assertThatThrownBy(() -> flowMetricsService.getProjectFlowMetrics(forbiddenProjectId, null, null, null))
                .isInstanceOf(ForbiddenException.class);

        verify(projectAccessGuard, org.mockito.Mockito.times(4)).requireViewer(projectId);
    }

    private ProjectMember member(UUID projectId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setProjectId(projectId);
        pm.setUserId(UUID.randomUUID());
        pm.setRole(role);
        return pm;
    }
}
