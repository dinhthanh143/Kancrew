package com.kancrew.ai;

import com.kancrew.admin.SystemSetting;
import com.kancrew.admin.SystemSettingRepository;
import com.kancrew.ai.AiRateLimiter.RateLimitResult;
import com.kancrew.common.exception.ApiException;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.common.exception.TooManyRequestsException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

@Component
public class AiPolicyGuard {

    private final SystemSettingRepository systemSettingRepository;
    private final ProjectRepository projectRepository;
    private final AiUsageLogRepository aiUsageLogRepository;
    private final AiRateLimiter aiRateLimiter;
    private final Clock clock;

    @Autowired
    public AiPolicyGuard(
            SystemSettingRepository systemSettingRepository,
            ProjectRepository projectRepository,
            AiUsageLogRepository aiUsageLogRepository,
            AiRateLimiter aiRateLimiter
    ) {
        this(systemSettingRepository, projectRepository, aiUsageLogRepository, aiRateLimiter, Clock.systemUTC());
    }

    AiPolicyGuard(
            SystemSettingRepository systemSettingRepository,
            ProjectRepository projectRepository,
            AiUsageLogRepository aiUsageLogRepository,
            AiRateLimiter aiRateLimiter,
            Clock clock
    ) {
        this.systemSettingRepository = systemSettingRepository;
        this.projectRepository = projectRepository;
        this.aiUsageLogRepository = aiUsageLogRepository;
        this.aiRateLimiter = aiRateLimiter;
        this.clock = clock;
    }

    public record PolicyDecision(boolean allowed, String blockCode, String message, ApiException strictException) {
        public static PolicyDecision allow() {
            return new PolicyDecision(true, null, null, null);
        }

        public static PolicyDecision deny(String blockCode, String message, ApiException exception) {
            return new PolicyDecision(false, blockCode, message, exception);
        }
    }

    public PolicyDecision evaluate(UUID projectId, UUID userId, ProjectRole actorRole, AiFeature feature) {
        // 1. Global AI Kill-Switch (highest priority)
        SystemSetting killSwitch = systemSettingRepository
                .findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY)
                .orElse(null);
        if (isKillSwitchEnabled(killSwitch)) {
            String reason = extractReason(killSwitch);
            String msg = reason.isBlank()
                    ? "AI features are temporarily disabled by system administrator"
                    : "AI features are temporarily disabled: " + reason;
            return PolicyDecision.deny("AI_DISABLED", msg, new ServiceUnavailableException("AI_DISABLED", msg));
        }

        // 2. Project existence, status, and AI toggles
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            return PolicyDecision.deny(
                    "PROJECT_ARCHIVED",
                    "AI cannot run on an archived project",
                    new ForbiddenException("PROJECT_ARCHIVED", "AI cannot run on an archived project")
            );
        }
        if (!project.isAiEnabled()) {
            return PolicyDecision.deny(
                    "PROJECT_AI_DISABLED",
                    "AI features are disabled for this project",
                    new ServiceUnavailableException("PROJECT_AI_DISABLED", "AI features are disabled for this project")
            );
        }
        if (actorRole == ProjectRole.MEMBER && !project.isAllowMemberAi()) {
            return PolicyDecision.deny(
                    "MEMBER_AI_DISABLED",
                    "Project owner has restricted AI usage to owners only",
                    new ForbiddenException("MEMBER_AI_DISABLED", "Project owner has restricted AI usage to owners only")
            );
        }

        // 3. Project monthly token quota
        Instant monthStart = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
                .withDayOfMonth(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant();
        long usedTokens = aiUsageLogRepository.sumTokensUsedByProjectSince(projectId, monthStart);
        if (usedTokens >= project.getAiMonthlyQuota()) {
            return PolicyDecision.deny(
                    "AI_QUOTA_EXCEEDED",
                    "Monthly AI token quota for this project has been exhausted",
                    new TooManyRequestsException("AI_QUOTA_EXCEEDED", "Monthly AI token quota for this project has been exhausted")
            );
        }

        // 4. Per-user rate limit
        RateLimitResult rateDecision = aiRateLimiter.tryConsume(userId, feature);
        if (!rateDecision.allowed()) {
            String msg = "Too many AI requests. Please retry after " + rateDecision.retryAfterSeconds() + " seconds";
            return PolicyDecision.deny(
                    "AI_RATE_LIMITED",
                    msg,
                    new TooManyRequestsException("AI_RATE_LIMITED", msg)
            );
        }

        return PolicyDecision.allow();
    }

    private boolean isKillSwitchEnabled(SystemSetting setting) {
        if (setting == null || setting.getSettingValue() == null) {
            return false;
        }
        Object enabledVal = setting.getSettingValue().get("enabled");
        if (enabledVal instanceof Boolean b) {
            return b;
        }
        return enabledVal != null && Boolean.parseBoolean(String.valueOf(enabledVal));
    }

    private String extractReason(SystemSetting setting) {
        if (setting == null || setting.getSettingValue() == null) {
            return "";
        }
        Map<String, Object> val = setting.getSettingValue();
        Object reason = val.get("reason");
        return reason != null ? String.valueOf(reason).trim() : "";
    }
}
