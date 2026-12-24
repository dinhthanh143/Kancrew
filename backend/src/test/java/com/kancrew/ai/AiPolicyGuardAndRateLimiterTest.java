package com.kancrew.ai;

import com.kancrew.admin.SystemSetting;
import com.kancrew.admin.SystemSettingRepository;
import com.kancrew.ai.AiPolicyGuard.PolicyDecision;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.common.exception.TooManyRequestsException;
import com.kancrew.config.AiProperties;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiPolicyGuardAndRateLimiterTest {

    @Mock private SystemSettingRepository systemSettingRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private AiUsageLogRepository aiUsageLogRepository;

    @Test
    void rateLimiterEnforcesPerUserFeatureWindowAndResetsAfterMinute() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-24T10:00:00Z"));
        AiProperties props = new AiProperties();
        props.setPerUserRequestsPerMinute(2);

        AiRateLimiter limiter = new AiRateLimiter(props, clock);
        UUID userId = UUID.randomUUID();

        assertThat(limiter.tryConsume(userId, AiFeature.STORY_BREAKDOWN).allowed()).isTrue();
        assertThat(limiter.tryConsume(userId, AiFeature.STORY_BREAKDOWN).allowed()).isTrue();

        AiRateLimiter.RateLimitResult third = limiter.tryConsume(userId, AiFeature.STORY_BREAKDOWN);
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfterSeconds()).isEqualTo(60L);

        // Separate feature bucket stays independent
        assertThat(limiter.tryConsume(userId, AiFeature.WEEKLY_REPORT).allowed()).isTrue();

        clock.advanceSeconds(61);
        assertThat(limiter.tryConsume(userId, AiFeature.STORY_BREAKDOWN).allowed()).isTrue();
    }

    @Test
    void policyGuardBlocksKillSwitchProjectDisabledMemberRestrictionAndQuota() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AiProperties props = new AiProperties();
        props.setPerUserRequestsPerMinute(5);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-24T10:00:00Z"), ZoneOffset.UTC);

        AiPolicyGuard guard = new AiPolicyGuard(
                systemSettingRepository,
                projectRepository,
                aiUsageLogRepository,
                new AiRateLimiter(props, fixedClock),
                fixedClock
        );

        // 1. Kill switch enabled -> AI_DISABLED (503)
        SystemSetting killSwitch = new SystemSetting();
        killSwitch.setSettingKey(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY);
        killSwitch.setSettingValue(Map.of("enabled", true, "reason", "Maintenance"));
        when(systemSettingRepository.findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY))
                .thenReturn(Optional.of(killSwitch));

        PolicyDecision killDecision = guard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.STORY_BREAKDOWN);
        assertThat(killDecision.allowed()).isFalse();
        assertThat(killDecision.blockCode()).isEqualTo("AI_DISABLED");
        assertThat(killDecision.strictException()).isInstanceOf(ServiceUnavailableException.class);

        // Disable kill switch
        killSwitch.setSettingValue(Map.of("enabled", false));

        // 2. Project AI disabled
        Project project = new Project();
        project.setId(projectId);
        project.setStatus(ProjectStatus.ACTIVE);
        project.setAiEnabled(false);
        project.setAllowMemberAi(true);
        project.setAiMonthlyQuota(10_000);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        PolicyDecision projDisabled = guard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.STORY_BREAKDOWN);
        assertThat(projDisabled.blockCode()).isEqualTo("PROJECT_AI_DISABLED");

        // 3. Member restricted when allowMemberAi = false
        project.setAiEnabled(true);
        project.setAllowMemberAi(false);
        PolicyDecision memberBlocked = guard.evaluate(projectId, userId, ProjectRole.MEMBER, AiFeature.STORY_BREAKDOWN);
        assertThat(memberBlocked.blockCode()).isEqualTo("MEMBER_AI_DISABLED");
        assertThat(memberBlocked.strictException()).isInstanceOf(ForbiddenException.class);

        // 4. Monthly quota exhausted -> AI_QUOTA_EXCEEDED (429)
        project.setAllowMemberAi(true);
        when(aiUsageLogRepository.sumTokensUsedByProjectSince(eq(projectId), any())).thenReturn(10_000L);
        PolicyDecision quotaBlocked = guard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.STORY_BREAKDOWN);
        assertThat(quotaBlocked.blockCode()).isEqualTo("AI_QUOTA_EXCEEDED");
        assertThat(quotaBlocked.strictException()).isInstanceOf(TooManyRequestsException.class);

        // 5. Under quota -> allowed
        when(aiUsageLogRepository.sumTokensUsedByProjectSince(eq(projectId), any())).thenReturn(2_500L);
        PolicyDecision allowed = guard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.STORY_BREAKDOWN);
        assertThat(allowed.allowed()).isTrue();
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advanceSeconds(long seconds) {
            this.instant = this.instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
