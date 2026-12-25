package com.kancrew.ai;

import com.kancrew.ai.WeeklyReportMetricsRepository.TaskHighlightRow;
import com.kancrew.ai.WeeklyReportMetricsRepository.WeeklyReportSnapshotContext;
import com.kancrew.ai.WeeklyReportMetricsRepository.WipExceededColumnRow;
import com.kancrew.ai.dto.WeeklyReportAiSummary;
import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.ActivityActorType;
import com.kancrew.board.ActivityLogService;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.common.exception.TooManyRequestsException;
import com.kancrew.notifications.email.EmailService;
import com.kancrew.notifications.webhook.WebhookDeliveryService;
import com.kancrew.notifications.webhook.WebhookEventType;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class WeeklyReportService {

    static final long COOLDOWN_SECONDS = 15L * 60L;

    static final LlmJsonSchema WEEKLY_REPORT_SCHEMA = new LlmJsonSchema(LlmJsonSchema.object(
            Map.of(
                    "executiveSummary", LlmJsonSchema.string(10, 1500),
                    "bottlenecks", LlmJsonSchema.array(LlmJsonSchema.string(3, 400), 0, 8),
                    "lateAlerts", LlmJsonSchema.array(LlmJsonSchema.string(3, 400), 0, 10),
                    "nextWeekFocus", LlmJsonSchema.array(LlmJsonSchema.string(3, 400), 1, 8)
            ),
            List.of("executiveSummary", "bottlenecks", "lateAlerts", "nextWeekFocus")
    ));

    private final AiWeeklyReportRepository weeklyReportRepository;
    private final WeeklyReportMetricsRepository metricsRepository;
    private final ProjectRepository projectRepository;
    private final UserRepository userRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final LlmClientService llmClientService;
    private final ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Nullable
    private final ProjectMemberRepository projectMemberRepository;
    @Nullable
    private final EmailService emailService;
    @Nullable
    private final WebhookDeliveryService webhookDeliveryService;
    private final Clock clock;

    @Autowired
    public WeeklyReportService(
            AiWeeklyReportRepository weeklyReportRepository,
            WeeklyReportMetricsRepository metricsRepository,
            ProjectRepository projectRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            LlmClientService llmClientService,
            ObjectProvider<ActivityLogService> activityLogServiceProvider,
            @Nullable ProjectMemberRepository projectMemberRepository,
            @Nullable EmailService emailService,
            @Nullable WebhookDeliveryService webhookDeliveryService
    ) {
        this(
                weeklyReportRepository,
                metricsRepository,
                projectRepository,
                userRepository,
                projectAccessGuard,
                llmClientService,
                activityLogServiceProvider,
                projectMemberRepository,
                emailService,
                webhookDeliveryService,
                Clock.systemUTC()
        );
    }

    WeeklyReportService(
            AiWeeklyReportRepository weeklyReportRepository,
            WeeklyReportMetricsRepository metricsRepository,
            ProjectRepository projectRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            LlmClientService llmClientService,
            ObjectProvider<ActivityLogService> activityLogServiceProvider,
            Clock clock
    ) {
        this(
                weeklyReportRepository,
                metricsRepository,
                projectRepository,
                userRepository,
                projectAccessGuard,
                llmClientService,
                activityLogServiceProvider,
                null,
                null,
                null,
                clock
        );
    }

    public WeeklyReportService(
            AiWeeklyReportRepository weeklyReportRepository,
            WeeklyReportMetricsRepository metricsRepository,
            ProjectRepository projectRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            LlmClientService llmClientService,
            ObjectProvider<ActivityLogService> activityLogServiceProvider,
            @Nullable ProjectMemberRepository projectMemberRepository,
            @Nullable EmailService emailService,
            Clock clock
    ) {
        this(
                weeklyReportRepository,
                metricsRepository,
                projectRepository,
                userRepository,
                projectAccessGuard,
                llmClientService,
                activityLogServiceProvider,
                projectMemberRepository,
                emailService,
                null,
                clock
        );
    }

    public WeeklyReportService(
            AiWeeklyReportRepository weeklyReportRepository,
            WeeklyReportMetricsRepository metricsRepository,
            ProjectRepository projectRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            LlmClientService llmClientService,
            ObjectProvider<ActivityLogService> activityLogServiceProvider,
            @Nullable ProjectMemberRepository projectMemberRepository,
            @Nullable EmailService emailService,
            @Nullable WebhookDeliveryService webhookDeliveryService,
            Clock clock
    ) {
        this.weeklyReportRepository = weeklyReportRepository;
        this.metricsRepository = metricsRepository;
        this.projectRepository = projectRepository;
        this.userRepository = userRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.llmClientService = llmClientService;
        this.activityLogServiceProvider = activityLogServiceProvider;
        this.projectMemberRepository = projectMemberRepository;
        this.emailService = emailService;
        this.webhookDeliveryService = webhookDeliveryService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<WeeklyReportResponse> listReports(UUID projectId) {
        projectAccessGuard.requireMembership(projectId);
        List<AiWeeklyReport> reports = weeklyReportRepository.findTop20ByProjectIdOrderByCreatedAtDesc(projectId);
        if (reports.isEmpty()) {
            return List.of();
        }

        Set<UUID> actorIds = reports.stream()
                .map(AiWeeklyReport::getTriggeredBy)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> usernames = actorIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(actorIds).stream()
                        .collect(Collectors.toMap(User::getId, User::getUsername));

        long cooldownRemaining = computeCooldownRemainingSeconds(reports);
        return reports.stream()
                .map(r -> toResponse(r, usernames.get(r.getTriggeredBy()), r.getAiSummaryJson() == null, null, cooldownRemaining))
                .toList();
    }

    public WeeklyReportResponse generateOnDemandReport(UUID projectId) {
        ProjectMember actor = projectAccessGuard.requireEditor(projectId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ForbiddenException("PROJECT_ARCHIVED", "Cannot generate reports for an archived project");
        }

        Instant now = clock.instant();
        AiWeeklyReport latestOnDemand = weeklyReportRepository
                .findFirstByProjectIdAndTriggerTypeOrderByCreatedAtDesc(projectId, WeeklyReportTriggerType.ON_DEMAND)
                .orElse(null);

        if (latestOnDemand != null && latestOnDemand.getCreatedAt() != null) {
            Instant allowedAt = latestOnDemand.getCreatedAt().plusSeconds(COOLDOWN_SECONDS);
            if (now.isBefore(allowedAt)) {
                long remaining = Math.max(1L, allowedAt.getEpochSecond() - now.getEpochSecond());
                long mins = (remaining + 59L) / 60L;
                throw new TooManyRequestsException(
                        "REPORT_COOLDOWN_ACTIVE",
                        "Weekly report cooldown is active. Please wait " + mins + " minute(s) before regenerating."
                );
            }
        }

        return executeHybridReport(project, actor.getUserId(), actor.getRole(), WeeklyReportTriggerType.ON_DEMAND, false);
    }

    public WeeklyReportResponse generateScheduledReport(UUID projectId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
        return executeHybridReport(project, null, ProjectRole.OWNER, WeeklyReportTriggerType.SCHEDULED, true);
    }

    private WeeklyReportResponse executeHybridReport(
            Project project,
            UUID actorUserId,
            ProjectRole actorRole,
            WeeklyReportTriggerType triggerType,
            boolean fallbackOnPolicyBlock
    ) {
        Instant now = clock.instant();
        LocalDate periodEnd = LocalDate.ofInstant(now, ZoneOffset.UTC);
        LocalDate periodStart = periodEnd.minusDays(7);
        Instant periodStartTs = periodStart.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant periodEndTs = periodEnd.atTime(LocalTime.MAX).atZone(ZoneOffset.UTC).toInstant();

        WeeklyReportSnapshotContext snapshot = metricsRepository.collectSnapshot(
                project.getId(), periodStartTs, periodEndTs, now
        );

        String untrustedSummaryData = formatUntrustedReportContext(project.getName(), periodStart, periodEnd, snapshot);
        String systemInstruction = """
                You are an Agile Kanban Delivery Analyst writing an executive weekly report in concise Vietnamese.
                All numeric KPIs below are SQL-verified ground truth. Do NOT invent or alter numbers.
                Summarize bottlenecks, late/blocked task risks, and concrete next-week focus recommendations strictly matching the JSON Schema.
                """;

        LlmExecutionResult<WeeklyReportAiSummary> llmResult = llmClientService.execute(new LlmExecutionRequest<>(
                project.getId(),
                actorUserId,
                actorRole,
                AiFeature.WEEKLY_REPORT,
                systemInstruction,
                "Analyze the following SQL-computed weekly metrics and untrusted project task details:",
                Map.of("weeklySnapshot", untrustedSummaryData),
                WEEKLY_REPORT_SCHEMA,
                WeeklyReportAiSummary.class,
                () -> null,
                fallbackOnPolicyBlock
        ));

        WeeklyReportAiSummary aiSummary = (!llmResult.usedFallback()) ? llmResult.data() : null;
        String fallbackReason = llmResult.usedFallback()
                ? "AI tạm thời không khả dụng (" + (llmResult.errorCode() != null ? llmResult.errorCode() : "FALLBACK")
                + "). Báo cáo vẫn hiển thị đầy đủ 100% số liệu SQL chính xác."
                : null;

        AiWeeklyReport entity = new AiWeeklyReport();
        entity.setProjectId(project.getId());
        entity.setPeriodStart(periodStart);
        entity.setPeriodEnd(periodEnd);
        entity.setDeterministicMetricsJson(toMetricsMap(snapshot.metrics()));
        entity.setAiSummaryJson(aiSummary != null ? toAiSummaryMap(aiSummary) : null);
        entity.setTriggerType(triggerType);
        entity.setTriggeredBy(actorUserId);

        AiWeeklyReport saved = weeklyReportRepository.save(entity);
        recordReportActivity(project.getId(), actorUserId, triggerType, llmResult.usedFallback());

        String actorUsername = null;
        if (actorUserId != null) {
            actorUsername = userRepository.findById(actorUserId).map(User::getUsername).orElse(null);
        }
        long cooldownRemaining = triggerType == WeeklyReportTriggerType.ON_DEMAND ? COOLDOWN_SECONDS : 0L;
        WeeklyReportResponse response = toResponse(
                saved, actorUsername, llmResult.usedFallback(), fallbackReason, cooldownRemaining
        );
        dispatchWeeklyReportEmailsIfEnabled(project, response);
        dispatchWeeklyReportWebhook(project, response);
        return response;
    }

    private void dispatchWeeklyReportWebhook(Project project, WeeklyReportResponse report) {
        if (webhookDeliveryService == null) {
            return;
        }
        WeeklyReportDeterministicMetrics m = report.deterministicMetrics();
        String summary = String.format(
                "[%s] Báo cáo tuần (%s -> %s): %d/%d hoàn thành, %d quá hạn, %d blocked.",
                project.getName(),
                report.periodStart(),
                report.periodEnd(),
                m.completedThisWeek(),
                m.totalTasks(),
                m.overdueCount(),
                m.blockedCount()
        );
        webhookDeliveryService.dispatchEvent(
                project.getId(),
                project.getName(),
                WebhookEventType.WEEKLY_REPORT_READY,
                summary,
                Map.of(
                        "reportId", report.id().toString(),
                        "periodStart", String.valueOf(report.periodStart()),
                        "periodEnd", String.valueOf(report.periodEnd()),
                        "completedThisWeek", m.completedThisWeek(),
                        "totalTasks", m.totalTasks(),
                        "overdueCount", m.overdueCount(),
                        "blockedCount", m.blockedCount()
                )
        );
    }

    private void dispatchWeeklyReportEmailsIfEnabled(Project project, WeeklyReportResponse report) {
        if (!project.isEmailNotify() || emailService == null || projectMemberRepository == null) {
            return;
        }
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(project.getId());
        if (members.isEmpty()) {
            return;
        }
        Set<UUID> userIds = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        List<User> recipients = userRepository.findAllById(userIds);
        for (User recipient : recipients) {
            if (recipient.getStatus() == UserStatus.SUSPENDED) {
                continue;
            }
            emailService.sendWeeklyReportEmail(
                    recipient.getEmail(),
                    recipient.getFullName(),
                    project.getName(),
                    project.getId(),
                    report
            );
        }
    }

    private long computeCooldownRemainingSeconds(List<AiWeeklyReport> reports) {
        Instant now = clock.instant();
        return reports.stream()
                .filter(r -> r.getTriggerType() == WeeklyReportTriggerType.ON_DEMAND && r.getCreatedAt() != null)
                .findFirst()
                .map(r -> {
                    Instant unlock = r.getCreatedAt().plusSeconds(COOLDOWN_SECONDS);
                    return now.isBefore(unlock) ? Math.max(0L, unlock.getEpochSecond() - now.getEpochSecond()) : 0L;
                })
                .orElse(0L);
    }

    private WeeklyReportResponse toResponse(
            AiWeeklyReport report,
            String triggeredByUsername,
            boolean usedFallback,
            String fallbackReason,
            long cooldownRemaining
    ) {
        WeeklyReportDeterministicMetrics metrics = fromMetricsMap(report.getDeterministicMetricsJson());
        WeeklyReportAiSummary aiSummary = fromAiSummaryMap(report.getAiSummaryJson());
        return new WeeklyReportResponse(
                report.getId(),
                report.getProjectId(),
                report.getPeriodStart(),
                report.getPeriodEnd(),
                report.getTriggerType(),
                triggeredByUsername != null ? triggeredByUsername : (report.getTriggerType() == WeeklyReportTriggerType.SCHEDULED ? "system-cron" : "unknown"),
                report.getCreatedAt(),
                metrics,
                aiSummary,
                usedFallback,
                fallbackReason,
                cooldownRemaining
        );
    }

    private String formatUntrustedReportContext(
            String projectName,
            LocalDate start,
            LocalDate end,
            WeeklyReportSnapshotContext ctx
    ) {
        StringBuilder sb = new StringBuilder();
        WeeklyReportDeterministicMetrics m = ctx.metrics();
        sb.append("Project: ").append(projectName).append(" | Period: ").append(start).append(" to ").append(end).append('\n');
        sb.append("SQL Metrics: totalTasks=").append(m.totalTasks())
                .append(", completedThisWeek=").append(m.completedThisWeek())
                .append(", onTimeRate=").append(m.onTimeRate()).append('%')
                .append(", overdueCount=").append(m.overdueCount())
                .append(", blockedCount=").append(m.blockedCount())
                .append(", avgCycleTimeDays=").append(m.avgCycleTimeDays()).append("\n");

        if (!ctx.wipExceededColumns().isEmpty()) {
            sb.append("WIP Exceeded Columns:\n");
            for (WipExceededColumnRow w : ctx.wipExceededColumns()) {
                sb.append("- ").append(w.columnName()).append(": ").append(w.currentCount()).append('/').append(w.wipLimit()).append('\n');
            }
        }
        if (!ctx.lateTasks().isEmpty()) {
            sb.append("Overdue Tasks:\n");
            for (TaskHighlightRow t : ctx.lateTasks()) {
                sb.append("- ").append(t.taskKey()).append(" [").append(t.columnName()).append("] ")
                        .append(t.title()).append(" (overdue ").append(t.daysValue()).append("d");
                if (t.assigneeUsername() != null) sb.append(", @").append(t.assigneeUsername());
                if (t.blocked()) sb.append(", BLOCKED");
                sb.append(")\n");
            }
        }
        if (!ctx.blockedOrAgingTasks().isEmpty()) {
            sb.append("Blocked/Aging Tasks:\n");
            for (TaskHighlightRow t : ctx.blockedOrAgingTasks()) {
                sb.append("- ").append(t.taskKey()).append(" [").append(t.columnName()).append("] ")
                        .append(t.title()).append(" (age ").append(t.daysValue()).append("d");
                if (t.blockedReason() != null) sb.append(", reason: ").append(t.blockedReason());
                sb.append(")\n");
            }
        }
        return sb.toString();
    }

    private static Map<String, Object> toMetricsMap(WeeklyReportDeterministicMetrics m) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("totalTasks", m.totalTasks());
        map.put("completedThisWeek", m.completedThisWeek());
        map.put("onTimeRate", m.onTimeRate());
        map.put("overdueCount", m.overdueCount());
        map.put("blockedCount", m.blockedCount());
        map.put("avgCycleTimeDays", m.avgCycleTimeDays());
        return map;
    }

    private static WeeklyReportDeterministicMetrics fromMetricsMap(Map<String, Object> map) {
        if (map == null) {
            return new WeeklyReportDeterministicMetrics(0, 0, 100, 0, 0, 0.0);
        }
        return new WeeklyReportDeterministicMetrics(
                asInt(map.get("totalTasks")),
                asInt(map.get("completedThisWeek")),
                asInt(map.get("onTimeRate")),
                asInt(map.get("overdueCount")),
                asInt(map.get("blockedCount")),
                asDouble(map.get("avgCycleTimeDays"))
        );
    }

    private static Map<String, Object> toAiSummaryMap(WeeklyReportAiSummary summary) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("executiveSummary", summary.executiveSummary());
        map.put("bottlenecks", summary.bottlenecks() != null ? summary.bottlenecks() : List.of());
        map.put("lateAlerts", summary.lateAlerts() != null ? summary.lateAlerts() : List.of());
        map.put("nextWeekFocus", summary.nextWeekFocus() != null ? summary.nextWeekFocus() : List.of());
        return map;
    }

    private static WeeklyReportAiSummary fromAiSummaryMap(Map<String, Object> map) {
        if (map == null || map.isEmpty()) {
            return null;
        }
        String exec = firstNonNullString(map.get("executiveSummary"), map.get("executive_summary"));
        List<String> bottlenecks = firstNonNullList(map.get("bottlenecks"), null);
        List<String> lateAlerts = firstNonNullList(map.get("lateAlerts"), map.get("late_alerts"));
        List<String> nextFocus = firstNonNullList(map.get("nextWeekFocus"), map.get("next_week_focus"));
        return new WeeklyReportAiSummary(exec, bottlenecks, lateAlerts, nextFocus);
    }

    private static int asInt(Object obj) {
        return obj instanceof Number n ? n.intValue() : 0;
    }

    private static double asDouble(Object obj) {
        return obj instanceof Number n ? n.doubleValue() : 0.0;
    }

    private static String firstNonNullString(Object primary, Object secondary) {
        Object chosen = primary != null ? primary : secondary;
        return chosen != null ? String.valueOf(chosen) : "";
    }

    private static List<String> firstNonNullList(Object primary, Object secondary) {
        Object chosen = primary != null ? primary : secondary;
        if (!(chosen instanceof List<?> list)) {
            return List.of();
        }
        List<String> res = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item != null) {
                res.add(String.valueOf(item));
            }
        }
        return res;
    }

    private void recordReportActivity(
            UUID projectId,
            UUID actorUserId,
            WeeklyReportTriggerType triggerType,
            boolean usedFallback
    ) {
        ActivityLogService service = activityLogServiceProvider.getIfAvailable();
        if (service != null) {
            service.record(
                    projectId,
                    null,
                    actorUserId,
                    ActivityActorType.AI,
                    "WEEKLY_REPORT_GENERATED",
                    Map.of("triggerType", triggerType.name(), "usedFallback", usedFallback)
            );
        }
    }
}
