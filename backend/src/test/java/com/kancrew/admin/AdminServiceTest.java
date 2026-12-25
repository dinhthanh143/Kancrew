package com.kancrew.admin;

import com.kancrew.admin.dto.AdminAiKillSwitchResponse;
import com.kancrew.admin.dto.AdminAiSummaryResponse;
import com.kancrew.admin.dto.AdminOverviewResponse;
import com.kancrew.admin.dto.AdminProjectMetadataResponse;
import com.kancrew.admin.dto.AdminUserResponse;
import com.kancrew.admin.dto.UpdateKillSwitchRequest;
import com.kancrew.admin.dto.UpdateProjectAiConfigRequest;
import com.kancrew.admin.dto.UpdateUserRoleRequest;
import com.kancrew.admin.dto.UpdateUserStatusRequest;
import com.kancrew.ai.AiFeature;
import com.kancrew.ai.AiUsageLog;
import com.kancrew.ai.AiUsageLogRepository;
import com.kancrew.ai.AiUsageStatus;
import com.kancrew.auth.RefreshTokenRepository;
import com.kancrew.auth.RefreshTokenService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.TaskRepository;
import com.kancrew.common.PageResponse;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private AiUsageLogRepository aiUsageLogRepository;
    @Mock private SystemSettingRepository systemSettingRepository;
    @Mock private SecurityAuditLogRepository securityAuditLogRepository;
    @Mock private SecurityAuditService securityAuditService;

    private AdminService adminService;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-12-26T04:00:00Z"), ZoneOffset.UTC);
        adminService = new AdminService(
                userRepository,
                refreshTokenRepository,
                refreshTokenService,
                projectRepository,
                projectMemberRepository,
                taskRepository,
                aiUsageLogRepository,
                systemSettingRepository,
                securityAuditLogRepository,
                securityAuditService,
                fixedClock
        );
    }

    @Test
    void computesOverviewAndUpdatesGlobalKillSwitch() {
        when(userRepository.count()).thenReturn(20L);
        when(userRepository.countByStatus(UserStatus.ACTIVE)).thenReturn(18L);
        when(userRepository.countByStatus(UserStatus.SUSPENDED)).thenReturn(2L);
        when(refreshTokenRepository.countDistinctActiveUsersSince(any())).thenReturn(6L, 14L);
        when(projectRepository.count()).thenReturn(8L);
        when(projectRepository.countByStatus(ProjectStatus.ACTIVE)).thenReturn(7L);
        when(projectRepository.countByStatus(ProjectStatus.ARCHIVED)).thenReturn(1L);
        when(taskRepository.count()).thenReturn(120L);

        SystemSetting ks = new SystemSetting();
        ks.setSettingKey(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY);
        ks.setSettingValue(Map.of("enabled", true, "reason", "Quota maintenance"));
        when(systemSettingRepository.findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY)).thenReturn(Optional.of(ks));

        when(aiUsageLogRepository.countByCreatedAtGreaterThanEqual(any())).thenReturn(45L);
        when(aiUsageLogRepository.countByCreatedAtGreaterThanEqualAndStatusIn(any(), any())).thenReturn(3L);
        when(aiUsageLogRepository.sumTokensAndCostSince(any()))
                .thenReturn(Collections.singletonList(new Object[] { 55000L, new BigDecimal("0.125000") }));

        AdminOverviewResponse overview = adminService.getOverview();
        assertThat(overview.totalUsers()).isEqualTo(20L);
        assertThat(overview.dau()).isEqualTo(6L);
        assertThat(overview.mau()).isEqualTo(14L);
        assertThat(overview.totalTasks()).isEqualTo(120L);
        assertThat(overview.aiKillSwitchEnabled()).isTrue();
        assertThat(overview.aiKillSwitchReason()).isEqualTo("Quota maintenance");
        assertThat(overview.aiTokensLast30Days()).isEqualTo(55000L);
        assertThat(overview.aiEstimatedCostUsdLast30Days()).isEqualByComparingTo("0.125000");

        UUID adminId = UUID.randomUUID();
        when(systemSettingRepository.save(any(SystemSetting.class))).thenAnswer(inv -> inv.getArgument(0));
        AdminAiKillSwitchResponse updated = adminService.updateKillSwitch(
                adminId, new UpdateKillSwitchRequest(false, "Restored"), "127.0.0.1"
        );
        assertThat(updated.enabled()).isFalse();
        assertThat(updated.reason()).isEqualTo("Restored");
        verify(securityAuditService).record(
                eq(adminId),
                eq("GLOBAL_AI_KILL_SWITCH_UPDATED"),
                eq("SYSTEM_SETTING"),
                eq(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY),
                any(),
                eq("127.0.0.1")
        );
    }

    @Test
    void suspendsUserRevokesSessionsAndBlocksSelfModification() {
        UUID adminId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();

        assertThatThrownBy(() -> adminService.updateUserStatus(
                adminId, adminId, new UpdateUserStatusRequest(UserStatus.SUSPENDED, "oops"), "127.0.0.1"
        )).isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> adminService.updateUserRole(
                adminId, adminId, new UpdateUserRoleRequest(SystemRole.STANDARD_USER), "127.0.0.1"
        )).isInstanceOf(BadRequestException.class);

        User user = new User();
        user.setId(targetId);
        user.setUsername("hoangnam");
        user.setEmail("nam@kancrew.vn");
        user.setFullName("Hoang Nam");
        user.setStatus(UserStatus.ACTIVE);
        user.setSystemRole(SystemRole.STANDARD_USER);

        when(userRepository.findById(targetId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AdminUserResponse suspended = adminService.updateUserStatus(
                adminId, targetId, new UpdateUserStatusRequest(UserStatus.SUSPENDED, "Abuse detected"), "10.1.1.1"
        );
        assertThat(suspended.status()).isEqualTo(UserStatus.SUSPENDED);
        verify(refreshTokenService).revokeAllForUser(targetId, "ADMIN_SUSPENDED");
        verify(securityAuditService).record(
                eq(adminId), eq("USER_SUSPENDED"), eq("USER"), eq(targetId.toString()), any(), eq("10.1.1.1")
        );

        // Role demotion revokes sessions too; granting SYSTEM_ADMIN does not revoke
        adminService.updateUserRole(adminId, targetId, new UpdateUserRoleRequest(SystemRole.SYSTEM_ADMIN), "10.1.1.1");
        verify(refreshTokenService, never()).revokeAllForUser(targetId, "SYSTEM_ROLE_REVOKED");

        adminService.updateUserRole(adminId, targetId, new UpdateUserRoleRequest(SystemRole.STANDARD_USER), "10.1.1.1");
        verify(refreshTokenService).revokeAllForUser(targetId, "SYSTEM_ROLE_REVOKED");
    }

    @Test
    @SuppressWarnings("unchecked")
    void listsMetadataOnlyProjectsUpdatesAiConfigAndAggregatesAiSummary() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        Project p = new Project();
        p.setId(projectId);
        p.setKeyPrefix("KC");
        p.setName("Kancrew Core");
        p.setOwnerId(ownerId);
        p.setAiEnabled(true);
        p.setAllowMemberAi(true);
        p.setAiMonthlyQuota(150000);
        p.setStatus(ProjectStatus.ACTIVE);

        User owner = new User();
        owner.setId(ownerId);
        owner.setUsername("dinhthanh");

        when(projectRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p)));
        when(userRepository.findAllById(any())).thenReturn(List.of(owner));
        when(projectMemberRepository.countMembersByProjectIds(List.of(projectId)))
                .thenReturn(Collections.singletonList(new Object[] { projectId, 5L }));
        when(taskRepository.countTasksByProjectIds(List.of(projectId)))
                .thenReturn(Collections.singletonList(new Object[] { projectId, 24L }));
        when(aiUsageLogRepository.sumTokensByProjectIdsSince(eq(List.of(projectId)), any()))
                .thenReturn(Collections.singletonList(new Object[] { projectId, 12000L }));

        PageResponse<AdminProjectMetadataResponse> page = adminService.listProjectsMetadata(null, null, 0, 20);
        assertThat(page.content()).hasSize(1);
        AdminProjectMetadataResponse item = page.content().get(0);
        assertThat(item.ownerUsername()).isEqualTo("dinhthanh");
        assertThat(item.memberCount()).isEqualTo(5L);
        assertThat(item.taskCount()).isEqualTo(24L);
        assertThat(item.aiTokensUsedThisMonth()).isEqualTo(12000L);

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(p));
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> inv.getArgument(0));
        AdminProjectMetadataResponse updatedCfg = adminService.updateProjectAiConfig(
                adminId, projectId, new UpdateProjectAiConfigRequest(false, null, 250000), "127.0.0.1"
        );
        assertThat(updatedCfg.aiEnabled()).isFalse();
        assertThat(updatedCfg.aiMonthlyQuota()).isEqualTo(250000);

        AiUsageLog logOk = new AiUsageLog();
        logOk.setProjectId(projectId);
        logOk.setFeature(AiFeature.STORY_BREAKDOWN);
        logOk.setPromptTokens(1000);
        logOk.setCompletionTokens(500);
        logOk.setEstimatedCostUsd(new BigDecimal("0.002000"));
        logOk.setStatus(AiUsageStatus.SUCCESS);
        logOk.setCreatedAt(Instant.parse("2026-12-25T10:00:00Z"));

        AiUsageLog logFail = new AiUsageLog();
        logFail.setProjectId(projectId);
        logFail.setFeature(AiFeature.WEEKLY_REPORT);
        logFail.setPromptTokens(500);
        logFail.setCompletionTokens(0);
        logFail.setEstimatedCostUsd(BigDecimal.ZERO);
        logFail.setStatus(AiUsageStatus.FALLBACK);
        logFail.setCreatedAt(Instant.parse("2026-12-25T12:00:00Z"));

        when(aiUsageLogRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanEqualOrderByCreatedAtDesc(any(), any()))
                .thenReturn(List.of(logOk, logFail));
        when(projectRepository.findAllById(any())).thenReturn(List.of(p));

        AdminAiSummaryResponse summary = adminService.getAiSummary(null, null);
        assertThat(summary.totalRequests()).isEqualTo(2L);
        assertThat(summary.totalTokens()).isEqualTo(2000L);
        assertThat(summary.failureOrFallbackCount()).isEqualTo(1L);
        assertThat(summary.errorRatePercent()).isEqualTo(50.0);
        assertThat(summary.topProjects()).hasSize(1);
        assertThat(summary.dailyStats()).hasSize(1);
    }
}
