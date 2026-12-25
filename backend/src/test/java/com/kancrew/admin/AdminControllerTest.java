package com.kancrew.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.admin.dto.AdminAiKillSwitchResponse;
import com.kancrew.admin.dto.AdminOverviewResponse;
import com.kancrew.admin.dto.AdminProjectMetadataResponse;
import com.kancrew.admin.dto.AdminUserResponse;
import com.kancrew.admin.dto.UpdateKillSwitchRequest;
import com.kancrew.admin.dto.UpdateProjectAiConfigRequest;
import com.kancrew.admin.dto.UpdateUserStatusRequest;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserStatus;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.PageResponse;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.SecurityConfig;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class AdminControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private AdminService adminService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesSystemAdminOnlyAndSupportsAdminConsoleEndpoints() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID standardId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        String standardToken = bearerToken(standardId, "dinhthanh", SystemRole.STANDARD_USER);
        String adminToken = bearerToken(adminId, "admin", SystemRole.SYSTEM_ADMIN);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/admin/overview"))
                .andExpect(status().isUnauthorized());

        // STANDARD_USER -> 403 Forbidden
        mockMvc.perform(get("/api/v1/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, standardToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/admin/ai/kill-switch")
                        .header(HttpHeaders.AUTHORIZATION, standardToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateKillSwitchRequest(true, "Hack"))))
                .andExpect(status().isForbidden());

        // SYSTEM_ADMIN -> 200 OK overview
        when(adminService.getOverview()).thenReturn(new AdminOverviewResponse(
                10, 9, 1, 5, 9, 4, 3, 1, 48, false, "", 12000, new BigDecimal("0.04"), 15, 1
        ));
        mockMvc.perform(get("/api/v1/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsers").value(10))
                .andExpect(jsonPath("$.data.totalTasks").value(48));

        // SYSTEM_ADMIN -> Update Kill-Switch
        when(adminService.updateKillSwitch(eq(adminId), any(), any()))
                .thenReturn(new AdminAiKillSwitchResponse(true, "Emergency stop", Instant.now(), adminId));
        mockMvc.perform(patch("/api/v1/admin/ai/kill-switch")
                        .header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateKillSwitchRequest(true, "Emergency stop"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true));

        // SYSTEM_ADMIN -> Suspend user
        when(adminService.updateUserStatus(eq(adminId), eq(targetUserId), any(), any()))
                .thenReturn(new AdminUserResponse(
                        targetUserId, "hoangnam", "nam@kancrew.vn", "Nam", null,
                        SystemRole.STANDARD_USER, UserStatus.SUSPENDED, true, null, Instant.now(), Instant.now()
                ));
        mockMvc.perform(patch("/api/v1/admin/users/" + targetUserId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateUserStatusRequest(UserStatus.SUSPENDED, "Policy"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));

        // Validation error on negative AI quota -> 400 Bad Request
        mockMvc.perform(patch("/api/v1/admin/projects/" + projectId + "/ai-config")
                        .header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateProjectAiConfigRequest(true, true, -50))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("aiMonthlyQuota"));

        // SYSTEM_ADMIN -> Archive project (metadata only response)
        when(adminService.setProjectStatus(eq(adminId), eq(projectId), eq(ProjectStatus.ARCHIVED), any()))
                .thenReturn(new AdminProjectMetadataResponse(
                        projectId, "KC", "Kancrew", targetUserId, "hoangnam",
                        ProjectStatus.ARCHIVED, false, false, 100000, 0, 3, 12, Instant.now(), Instant.now()
                ));
        mockMvc.perform(post("/api/v1/admin/projects/" + projectId + "/archive")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"))
                .andExpect(jsonPath("$.data.taskCount").value(12));

        // SYSTEM_ADMIN -> Paginated Audit Logs
        when(adminService.listAuditLogs(any(), any(), any(), any(), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true, false, false));
        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
    }

    private String bearerToken(UUID userId, String username, SystemRole role) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setEmail(username + "@kancrew.vn");
        u.setSystemRole(role);
        return "Bearer " + jwtService.issueAccessToken(u);
    }
}
