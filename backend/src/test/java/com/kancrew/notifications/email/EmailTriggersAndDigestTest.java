package com.kancrew.notifications.email;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.ai.AiWeeklyReport;
import com.kancrew.ai.AiWeeklyReportRepository;
import com.kancrew.ai.LlmClientService;
import com.kancrew.ai.LlmExecutionResult;
import com.kancrew.ai.WeeklyReportMetricsRepository;
import com.kancrew.ai.WeeklyReportMetricsRepository.WeeklyReportSnapshotContext;
import com.kancrew.ai.WeeklyReportService;
import com.kancrew.ai.dto.WeeklyReportAiSummary;
import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import com.kancrew.auth.AuthService;
import com.kancrew.auth.EmailVerificationTokenRepository;
import com.kancrew.auth.PasswordResetTokenRepository;
import com.kancrew.auth.RefreshTokenService;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.auth.dto.RegisterRequest;
import com.kancrew.auth.validation.AuthValidationService;
import com.kancrew.board.ActivityLogService;
import com.kancrew.board.Task;
import com.kancrew.board.TaskRepository;
import com.kancrew.config.AuthRateLimitProperties;
import com.kancrew.config.JwtProperties;
import com.kancrew.contacts.UserContactRepository;
import com.kancrew.project.InvitationStatus;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectInvitationRepository;
import com.kancrew.project.ProjectInvitationService;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import com.kancrew.project.dto.InviteMemberRequest;
import com.kancrew.auth.IssuedTokens;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailTriggersAndDigestTest {

    @Mock private UserRepository userRepository;
    @Mock private AuthValidationService authValidationService;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailVerificationTokenRepository emailVerificationTokenRepository;
    @Mock private ProjectInvitationRepository projectInvitationRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private SecurityAuditService securityAuditService;
    @Mock private EmailService emailService;

    @Mock private ProjectRepository projectRepository;
    @Mock private UserContactRepository userContactRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;

    @Mock private AiWeeklyReportRepository weeklyReportRepository;
    @Mock private WeeklyReportMetricsRepository metricsRepository;
    @Mock private LlmClientService llmClientService;
    @Mock private ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Mock private TaskRepository taskRepository;

    @Test
    void authServiceDispatchesVerificationAndPasswordResetEmails() {
        AuthService authService = new AuthService(
                userRepository,
                authValidationService,
                refreshTokenService,
                passwordResetTokenRepository,
                emailVerificationTokenRepository,
                projectInvitationRepository,
                projectMemberRepository,
                passwordEncoder,
                new JwtProperties(),
                new AuthRateLimitProperties(),
                securityAuditService,
                emailService
        );

        UUID userId = UUID.randomUUID();
        when(passwordEncoder.encode(any())).thenReturn("bcrypt-hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });
        when(refreshTokenService.issueSessionTokens(any(), any(), any()))
                .thenReturn(new IssuedTokens("jwt-access", "raw-refresh", UUID.randomUUID(), UUID.randomUUID(), userId));

        authService.register(new RegisterRequest("thanhdd", "Dinh Thanh", "Thanh@Kancrew.VN", "Pass1234", null), "UA", "127.0.0.1");
        verify(emailService).sendVerificationEmail(eq("thanh@kancrew.vn"), eq("Dinh Thanh"), anyString());

        User existing = new User();
        existing.setId(userId);
        existing.setEmail("thanh@kancrew.vn");
        existing.setFullName("Dinh Thanh");
        existing.setStatus(UserStatus.ACTIVE);
        when(userRepository.findByEmail("thanh@kancrew.vn")).thenReturn(Optional.of(existing));

        authService.requestPasswordReset("THANH@KANCREW.VN", "127.0.0.1");
        verify(emailService).sendPasswordResetEmail(eq("thanh@kancrew.vn"), eq("Dinh Thanh"), anyString());

        // Anti-enumeration: unknown email must NOT dispatch email
        when(userRepository.findByEmail("missing@kancrew.vn")).thenReturn(Optional.empty());
        authService.requestPasswordReset("missing@kancrew.vn", "127.0.0.1");
        verify(emailService, never()).sendPasswordResetEmail(eq("missing@kancrew.vn"), any(), any());
    }

    @Test
    void invitationServiceDispatchesInviteEmailWhenCreated() {
        ProjectInvitationService inviteService = new ProjectInvitationService(
                projectInvitationRepository,
                projectRepository,
                projectMemberRepository,
                userRepository,
                userContactRepository,
                projectAccessGuard,
                securityAuditService,
                emailService
        );

        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        Project project = new Project();
        project.setId(projectId);
        project.setName("Board Go");

        User owner = new User();
        owner.setId(ownerId);
        owner.setUsername("owner1");

        when(userRepository.findByEmail("guest@kancrew.vn")).thenReturn(Optional.empty());
        when(projectInvitationRepository.existsByProjectIdAndTargetEmailIgnoreCaseAndStatusAndExpiresAtAfter(
                eq(projectId), eq("guest@kancrew.vn"), eq(InvitationStatus.PENDING), any()
        )).thenReturn(false);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(ownerId)).thenReturn(Optional.of(owner));

        inviteService.inviteByIdentifier(projectId, ownerId, new InviteMemberRequest("guest@kancrew.vn", ProjectRole.MEMBER));

        verify(emailService).sendProjectInviteEmail(
                eq("guest@kancrew.vn"), eq("Board Go"), eq("owner1"), eq(ProjectRole.MEMBER), anyString()
        );
    }

    @Test
    void weeklyReportServiceSendsEmailsOnlyWhenEmailNotifyEnabled() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-21T01:00:00Z"), ZoneOffset.UTC);
        WeeklyReportService reportService = new WeeklyReportService(
                weeklyReportRepository,
                metricsRepository,
                projectRepository,
                userRepository,
                projectAccessGuard,
                llmClientService,
                activityLogServiceProvider,
                projectMemberRepository,
                emailService,
                fixedClock
        );

        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID suspendedId = UUID.randomUUID();

        Project project = new Project();
        project.setId(projectId);
        project.setName("Kancrew Weekly");
        project.setStatus(ProjectStatus.ACTIVE);
        project.setEmailNotify(true);

        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(metricsRepository.collectSnapshot(eq(projectId), any(), any(), any()))
                .thenReturn(new WeeklyReportSnapshotContext(
                        new WeeklyReportDeterministicMetrics(10, 5, 100, 0, 0, 1.2),
                        List.of(),
                        List.of(),
                        List.of()
                ));
        when(llmClientService.execute(any()))
                .thenReturn(LlmExecutionResult.success(
                        false,
                        10,
                        10,
                        0,
                        null,
                        new WeeklyReportAiSummary("Tiến độ tốt.", List.of(), List.of(), List.of("Tiếp tục"))
                ));
        when(weeklyReportRepository.save(any(AiWeeklyReport.class))).thenAnswer(inv -> {
            AiWeeklyReport r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        ProjectMember ownerMember = new ProjectMember();
        ownerMember.setProjectId(projectId);
        ownerMember.setUserId(ownerId);
        ownerMember.setRole(ProjectRole.OWNER);

        ProjectMember suspendedMember = new ProjectMember();
        suspendedMember.setProjectId(projectId);
        suspendedMember.setUserId(suspendedId);
        suspendedMember.setRole(ProjectRole.MEMBER);

        User ownerUser = new User();
        ownerUser.setId(ownerId);
        ownerUser.setEmail("owner@kancrew.vn");
        ownerUser.setFullName("Owner One");
        ownerUser.setStatus(UserStatus.ACTIVE);

        User suspendedUser = new User();
        suspendedUser.setId(suspendedId);
        suspendedUser.setEmail("locked@kancrew.vn");
        suspendedUser.setFullName("Locked User");
        suspendedUser.setStatus(UserStatus.SUSPENDED);

        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId))
                .thenReturn(List.of(ownerMember, suspendedMember));
        when(userRepository.findAllById(any())).thenReturn(List.of(ownerUser, suspendedUser));

        reportService.generateScheduledReport(projectId);

        verify(emailService).sendWeeklyReportEmail(eq("owner@kancrew.vn"), eq("Owner One"), eq("Kancrew Weekly"), eq(projectId), any());
        verify(emailService, never()).sendWeeklyReportEmail(eq("locked@kancrew.vn"), any(), any(), any(), any());
    }

    @Test
    void overdueDigestServiceSendsOwnerAllTasksAndAssigneeOnlyOwnTasks() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-22T01:30:00Z"), ZoneOffset.UTC);
        OverdueTaskDigestService digestService = new OverdueTaskDigestService(
                projectRepository, taskRepository, projectMemberRepository, userRepository, emailService, fixedClock
        );

        UUID enabledProjId = UUID.randomUUID();
        UUID mutedProjId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID memberAId = UUID.randomUUID();
        UUID memberBId = UUID.randomUUID();

        Project enabledProj = new Project();
        enabledProj.setId(enabledProjId);
        enabledProj.setName("Active Notify");
        enabledProj.setStatus(ProjectStatus.ACTIVE);
        enabledProj.setEmailNotify(true);

        Project mutedProj = new Project();
        mutedProj.setId(mutedProjId);
        mutedProj.setName("Muted");
        mutedProj.setStatus(ProjectStatus.ACTIVE);
        mutedProj.setEmailNotify(false);

        when(projectRepository.findByStatus(ProjectStatus.ACTIVE)).thenReturn(List.of(enabledProj, mutedProj));

        Task t1 = new Task();
        t1.setTaskKey("KAN-1");
        t1.setTitle("Task của A");
        t1.setAssigneeId(memberAId);
        t1.setDueDate(Instant.parse("2026-12-20T00:00:00Z"));

        Task t2 = new Task();
        t2.setTaskKey("KAN-2");
        t2.setTitle("Task chưa gán");
        t2.setAssigneeId(null);
        t2.setDueDate(Instant.parse("2026-12-21T00:00:00Z"));

        when(taskRepository.findOverdueOpenTasks(enabledProjId, fixedClock.instant())).thenReturn(List.of(t1, t2));

        ProjectMember mOwner = new ProjectMember();
        mOwner.setUserId(ownerId);
        mOwner.setRole(ProjectRole.OWNER);

        ProjectMember mA = new ProjectMember();
        mA.setUserId(memberAId);
        mA.setRole(ProjectRole.MEMBER);

        ProjectMember mB = new ProjectMember();
        mB.setUserId(memberBId);
        mB.setRole(ProjectRole.MEMBER);

        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(enabledProjId))
                .thenReturn(List.of(mOwner, mA, mB));

        User uOwner = new User();
        uOwner.setId(ownerId);
        uOwner.setUsername("boss");
        uOwner.setEmail("boss@kancrew.vn");
        uOwner.setFullName("Boss");
        uOwner.setStatus(UserStatus.ACTIVE);

        User uA = new User();
        uA.setId(memberAId);
        uA.setUsername("devA");
        uA.setEmail("deva@kancrew.vn");
        uA.setFullName("Dev A");
        uA.setStatus(UserStatus.ACTIVE);

        User uB = new User();
        uB.setId(memberBId);
        uB.setUsername("devB");
        uB.setEmail("devb@kancrew.vn");
        uB.setFullName("Dev B");
        uB.setStatus(UserStatus.ACTIVE);

        when(userRepository.findAllById(any())).thenReturn(List.of(uOwner, uA, uB));
        when(emailService.sendOverdueDigestEmail(anyString(), anyString(), anyString(), eq(enabledProjId), any()))
                .thenReturn(EmailDeliveryResult.SENT);

        int sent = digestService.sendDailyOverdueDigests();
        assertThat(sent).isEqualTo(2);

        // Owner receives both t1 & t2; Member A receives only t1; Member B has 0 overdue -> skipped
        verify(emailService).sendOverdueDigestEmail(
                eq("boss@kancrew.vn"), eq("Boss"), eq("Active Notify"), eq(enabledProjId),
                eq(List.of(
                        new OverdueTaskItem("KAN-1", "Task của A", t1.getDueDate(), "devA"),
                        new OverdueTaskItem("KAN-2", "Task chưa gán", t2.getDueDate(), null)
                ))
        );
        verify(emailService).sendOverdueDigestEmail(
                eq("deva@kancrew.vn"), eq("Dev A"), eq("Active Notify"), eq(enabledProjId),
                eq(List.of(new OverdueTaskItem("KAN-1", "Task của A", t1.getDueDate(), "devA")))
        );
        verify(emailService, never()).sendOverdueDigestEmail(eq("devb@kancrew.vn"), any(), any(), any(), any());
        verify(taskRepository, never()).findOverdueOpenTasks(eq(mutedProjId), any());
    }
}
