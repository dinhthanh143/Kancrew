package com.kancrew.ai;

import com.kancrew.ai.WeeklyReportMetricsRepository.TaskHighlightRow;
import com.kancrew.ai.WeeklyReportMetricsRepository.WeeklyReportSnapshotContext;
import com.kancrew.ai.WeeklyReportMetricsRepository.WipExceededColumnRow;
import com.kancrew.ai.dto.WeeklyReportAiSummary;
import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.ActivityActorType;
import com.kancrew.board.ActivityLogService;
import com.kancrew.common.exception.TooManyRequestsException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WeeklyReportServiceAndSchedulerTest {

    @Mock private AiWeeklyReportRepository weeklyReportRepository;
    @Mock private WeeklyReportMetricsRepository metricsRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private LlmClientService llmClientService;
    @Mock private ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Mock private ActivityLogService activityLogService;

    private static final Instant FIXED_NOW = Instant.parse("2026-12-24T08:00:00Z");
    private WeeklyReportService service;

    @BeforeEach
    void setUp() {
        service = new WeeklyReportService(
                weeklyReportRepository,
                metricsRepository,
                projectRepository,
                userRepository,
                projectAccessGuard,
                llmClientService,
                activityLogServiceProvider,
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void listReportsNormalizesSnakeAndCamelJsonSnapshotsAndComputesCooldown() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(projectAccessGuard.requireMembership(projectId)).thenReturn(member(projectId, ownerId, ProjectRole.VIEWER));

        AiWeeklyReport seeded = new AiWeeklyReport();
        seeded.setId(UUID.randomUUID());
        seeded.setProjectId(projectId);
        seeded.setPeriodStart(LocalDate.of(2026, 12, 17));
        seeded.setPeriodEnd(LocalDate.of(2026, 12, 24));
        seeded.setTriggerType(WeeklyReportTriggerType.ON_DEMAND);
        seeded.setTriggeredBy(ownerId);
        seeded.setCreatedAt(FIXED_NOW.minusSeconds(300)); // 5 minutes ago -> 600s cooldown left
        seeded.setDeterministicMetricsJson(Map.of(
                "totalTasks", 9,
                "completedThisWeek", 1,
                "onTimeRate", 67,
                "overdueCount", 2,
                "blockedCount", 1,
                "avgCycleTimeDays", 3.2
        ));
        seeded.setAiSummaryJson(Map.of(
                "executive_summary", "Tiến độ ổn định.",
                "bottlenecks", List.of("Doing vượt WIP"),
                "late_alerts", List.of("KC-04 trễ"),
                "next_week_focus", List.of("Giải quyết KC-04")
        ));

        when(weeklyReportRepository.findTop20ByProjectIdOrderByCreatedAtDesc(projectId)).thenReturn(List.of(seeded));
        User owner = new User();
        owner.setId(ownerId);
        owner.setUsername("dinhthanh");
        when(userRepository.findAllById(any())).thenReturn(List.of(owner));

        List<WeeklyReportResponse> reports = service.listReports(projectId);

        assertThat(reports).hasSize(1);
        assertThat(reports.get(0).triggeredByUsername()).isEqualTo("dinhthanh");
        assertThat(reports.get(0).cooldownRemainingSeconds()).isEqualTo(600L);
        assertThat(reports.get(0).deterministicMetrics().onTimeRate()).isEqualTo(67);
        assertThat(reports.get(0).aiSummary().executiveSummary()).isEqualTo("Tiến độ ổn định.");
        assertThat(reports.get(0).aiSummary().lateAlerts()).containsExactly("KC-04 trễ");
    }

    @Test
    @SuppressWarnings("unchecked")
    void enforces15MinCooldownGeneratesHybridSnapshotAndSupportsSqlFallback() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, ownerId, ProjectRole.OWNER));

        Project project = new Project();
        project.setId(projectId);
        project.setName("Kancrew Core");
        project.setStatus(ProjectStatus.ACTIVE);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        // 1. Cooldown active (10m ago) -> 429 REPORT_COOLDOWN_ACTIVE
        AiWeeklyReport recent = new AiWeeklyReport();
        recent.setCreatedAt(FIXED_NOW.minusSeconds(600));
        when(weeklyReportRepository.findFirstByProjectIdAndTriggerTypeOrderByCreatedAtDesc(
                projectId, WeeklyReportTriggerType.ON_DEMAND
        )).thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> service.generateOnDemandReport(projectId))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(ex -> assertThat(((TooManyRequestsException) ex).getCode()).isEqualTo("REPORT_COOLDOWN_ACTIVE"));

        // 2. Cooldown elapsed (16m ago) -> runs SQL + LLM
        recent.setCreatedAt(FIXED_NOW.minusSeconds(960));
        WeeklyReportDeterministicMetrics sqlMetrics = new WeeklyReportDeterministicMetrics(9, 2, 75, 1, 1, 2.8);
        when(metricsRepository.collectSnapshot(eq(projectId), any(), any(), any())).thenReturn(
                new WeeklyReportSnapshotContext(
                        sqlMetrics,
                        List.of(new TaskHighlightRow("KC-04", "Fix Guard", "Doing", "hoangnam", true, "Waiting", 2.0)),
                        List.of(),
                        List.of(new WipExceededColumnRow("Doing", 4, 3))
                )
        );
        when(llmClientService.execute(any(LlmExecutionRequest.class))).thenReturn(
                LlmExecutionResult.success(
                        false,
                        500,
                        200,
                        450,
                        null,
                        new WeeklyReportAiSummary(
                                "Tóm tắt tuần",
                                List.of("Doing vượt WIP 4/3"),
                                List.of("KC-04 trễ 2 ngày"),
                                List.of("Gỡ block KC-04")
                        )
                )
        );
        when(weeklyReportRepository.save(any(AiWeeklyReport.class))).thenAnswer(inv -> {
            AiWeeklyReport e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            e.setCreatedAt(FIXED_NOW);
            return e;
        });
        when(activityLogServiceProvider.getIfAvailable()).thenReturn(activityLogService);

        WeeklyReportResponse generated = service.generateOnDemandReport(projectId);
        assertThat(generated.usedFallback()).isFalse();
        assertThat(generated.deterministicMetrics().completedThisWeek()).isEqualTo(2);
        assertThat(generated.aiSummary().executiveSummary()).isEqualTo("Tóm tắt tuần");
        assertThat(generated.cooldownRemainingSeconds()).isEqualTo(900L);
        verify(activityLogService).record(eq(projectId), eq(null), eq(ownerId), eq(ActivityActorType.AI), eq("WEEKLY_REPORT_GENERATED"), any());

        // 3. LLM Fallback still preserves 100% SQL deterministic metrics
        when(weeklyReportRepository.findFirstByProjectIdAndTriggerTypeOrderByCreatedAtDesc(
                projectId, WeeklyReportTriggerType.ON_DEMAND
        )).thenReturn(Optional.empty());
        when(llmClientService.execute(any(LlmExecutionRequest.class))).thenReturn(
                LlmExecutionResult.fallback("LLM_MALFORMED_JSON", "Bad JSON", 100, 20, 600, null)
        );

        WeeklyReportResponse fallbackReport = service.generateOnDemandReport(projectId);
        assertThat(fallbackReport.usedFallback()).isTrue();
        assertThat(fallbackReport.aiSummary()).isNull();
        assertThat(fallbackReport.deterministicMetrics().totalTasks()).isEqualTo(9);
        assertThat(fallbackReport.deterministicMetrics().overdueCount()).isEqualTo(1);
    }

    @Test
    void mondaySchedulerRunsAllActiveProjectsAndIsolatesFailures() {
        WeeklyReportService mockReportService = mock(WeeklyReportService.class);
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();

        Project proj1 = new Project();
        proj1.setId(p1);
        Project proj2 = new Project();
        proj2.setId(p2);

        when(projectRepository.findByStatus(ProjectStatus.ACTIVE)).thenReturn(List.of(proj1, proj2));
        when(mockReportService.generateScheduledReport(p1)).thenThrow(new RuntimeException("DB glitch"));

        WeeklyReportScheduler scheduler = new WeeklyReportScheduler(projectRepository, mockReportService);
        scheduler.runMondayMorningReports();

        verify(mockReportService, times(1)).generateScheduledReport(p1);
        verify(mockReportService, times(1)).generateScheduledReport(p2);
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }
}
