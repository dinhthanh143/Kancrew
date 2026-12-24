package com.kancrew.ai;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.ai.dto.WeeklyReportAiSummary;
import com.kancrew.ai.dto.WeeklyReportDeterministicMetrics;
import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.common.exception.TooManyRequestsException;
import com.kancrew.config.SecurityConfig;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = WeeklyReportController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class WeeklyReportControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private WeeklyReportService weeklyReportService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesRbacCooldownAndKillSwitchOnWeeklyReportsEndpoints() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, outsiderId)).thenReturn(Optional.empty());
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerId))
                .thenReturn(Optional.of(member(projectId, ownerId, ProjectRole.OWNER)));

        String outsiderToken = bearerToken(outsiderId, "outsider");
        String viewerToken = bearerToken(viewerId, "viewer");
        String ownerToken = bearerToken(ownerId, "owner");

        WeeklyReportResponse sample = new WeeklyReportResponse(
                UUID.randomUUID(),
                projectId,
                LocalDate.of(2026, 12, 17),
                LocalDate.of(2026, 12, 24),
                WeeklyReportTriggerType.ON_DEMAND,
                "owner",
                Instant.now(),
                new WeeklyReportDeterministicMetrics(9, 1, 67, 2, 1, 3.2),
                new WeeklyReportAiSummary("Ổn định", List.of("WIP"), List.of("KC-04"), List.of("Fix")),
                false,
                null,
                900L
        );

        // Outsider -> 403 PROJECT_ACCESS_DENIED
        mockMvc.perform(get("/api/v1/projects/{projectId}/ai/weekly-reports", projectId)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        // VIEWER can read saved reports, blocked from on-demand generate
        when(weeklyReportService.listReports(projectId)).thenReturn(List.of(sample));
        mockMvc.perform(get("/api/v1/projects/{projectId}/ai/weekly-reports", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].deterministicMetrics.onTimeRate").value(67));

        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/weekly-reports/generate", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isForbidden());

        // OWNER -> generate 201 Created
        when(weeklyReportService.generateOnDemandReport(projectId)).thenReturn(sample);
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/weekly-reports/generate", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.cooldownRemainingSeconds").value(900));

        // Cooldown -> 429 REPORT_COOLDOWN_ACTIVE
        doThrow(new TooManyRequestsException("REPORT_COOLDOWN_ACTIVE", "Wait 15 minutes"))
                .when(weeklyReportService).generateOnDemandReport(projectId);
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/weekly-reports/generate", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("REPORT_COOLDOWN_ACTIVE"));

        // Kill-Switch -> 503 AI_DISABLED
        doThrow(new ServiceUnavailableException("AI_DISABLED", "Disabled"))
                .when(weeklyReportService).generateOnDemandReport(projectId);
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/weekly-reports/generate", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI_DISABLED"));
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private String bearerToken(UUID userId, String username) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setEmail(username + "@kancrew.vn");
        u.setSystemRole(SystemRole.STANDARD_USER);
        return "Bearer " + jwtService.issueAccessToken(u);
    }
}
