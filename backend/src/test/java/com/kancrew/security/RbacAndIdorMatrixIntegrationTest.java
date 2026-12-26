package com.kancrew.security;

import com.kancrew.admin.AdminController;
import com.kancrew.admin.AdminService;
import com.kancrew.admin.SecurityAuditService;
import com.kancrew.admin.dto.AdminOverviewResponse;
import com.kancrew.ai.BoardCopilotController;
import com.kancrew.ai.BoardCopilotService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.ColumnController;
import com.kancrew.board.ColumnService;
import com.kancrew.board.TaskController;
import com.kancrew.board.TaskService;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.SecurityConfig;
import com.kancrew.notifications.webhook.ProjectWebhookController;
import com.kancrew.notifications.webhook.ProjectWebhookService;
import com.kancrew.project.ProjectController;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectService;
import com.kancrew.project.ProjectMemberService;
import com.kancrew.project.ProjectInvitationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        ProjectController.class,
        ColumnController.class,
        TaskController.class,
        BoardCopilotController.class,
        ProjectWebhookController.class,
        AdminController.class
})
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class RbacAndIdorMatrixIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @MockitoBean private ProjectService projectService;
    @MockitoBean private ProjectMemberService projectMemberService;
    @MockitoBean private ProjectInvitationService projectInvitationService;
    @MockitoBean private ColumnService columnService;
    @MockitoBean private TaskService taskService;
    @MockitoBean private BoardCopilotService boardCopilotService;
    @MockitoBean private ProjectWebhookService projectWebhookService;
    @MockitoBean private AdminService adminService;

    @Test
    void enforcesDualScopeRbacAndIdorMatrixAcrossAllRoles() throws Exception {
        UUID project1 = UUID.randomUUID();
        UUID project2 = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(project1, viewerId))
                .thenReturn(Optional.of(membership(project1, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(project1, memberId))
                .thenReturn(Optional.of(membership(project1, memberId, ProjectRole.MEMBER)));
        when(projectMemberRepository.findByProjectIdAndUserId(project1, ownerId))
                .thenReturn(Optional.of(membership(project1, ownerId, ProjectRole.OWNER)));

        // Non-members & SYSTEM_ADMIN do NOT have project_members rows on project2
        when(projectMemberRepository.findByProjectIdAndUserId(project2, ownerId)).thenReturn(Optional.empty());
        when(projectMemberRepository.findByProjectIdAndUserId(project2, adminId)).thenReturn(Optional.empty());

        when(columnService.listColumns(project1)).thenReturn(List.of());
        when(taskService.listTasks(eq(project1), any())).thenReturn(List.of());
        when(projectWebhookService.listWebhooks(project1)).thenReturn(List.of());
        when(adminService.getOverview()).thenReturn(new AdminOverviewResponse(
                6, 6, 0, 3, 6, 2, 2, 0, 20, false, "", 0, BigDecimal.ZERO, 0, 0
        ));

        String viewerJwt = bearer(viewerId, "viewer1", SystemRole.STANDARD_USER);
        String memberJwt = bearer(memberId, "member1", SystemRole.STANDARD_USER);
        String ownerJwt = bearer(ownerId, "owner1", SystemRole.STANDARD_USER);
        String adminJwt = bearer(adminId, "sysadmin", SystemRole.SYSTEM_ADMIN);

        // 1. Guest (Unauthenticated) -> 401 everywhere
        mockMvc.perform(get("/api/v1/projects/" + project1 + "/columns"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/overview"))
                .andExpect(status().isUnauthorized());

        // 2. VIEWER in project1 -> Read allowed (200), Write / Copilot Confirm / Webhooks / Admin blocked (403)
        mockMvc.perform(get("/api/v1/projects/" + project1 + "/columns")
                        .header(HttpHeaders.AUTHORIZATION, viewerJwt))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/" + project1 + "/tasks")
                        .header(HttpHeaders.AUTHORIZATION, viewerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Blocked\",\"columnId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/projects/" + project1 + "/ai/copilot/confirm")
                        .header(HttpHeaders.AUTHORIZATION, viewerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"CREATE_TASK\",\"title\":\"Hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects/" + project1 + "/webhooks")
                        .header(HttpHeaders.AUTHORIZATION, viewerJwt))
                .andExpect(status().isForbidden());

        // 3. MEMBER in project1 -> Board read allowed (200), Owner-only Archive/Webhooks & Admin blocked (403)
        mockMvc.perform(get("/api/v1/projects/" + project1 + "/tasks")
                        .header(HttpHeaders.AUTHORIZATION, memberJwt))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/projects/" + project1 + "/webhooks")
                        .header(HttpHeaders.AUTHORIZATION, memberJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/projects/" + project1 + "/archive")
                        .header(HttpHeaders.AUTHORIZATION, memberJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, memberJwt))
                .andExpect(status().isForbidden());

        // 4. OWNER in project1 -> Webhooks allowed (200), Foreign project2 IDOR blocked (403), Admin blocked (403)
        mockMvc.perform(get("/api/v1/projects/" + project1 + "/webhooks")
                        .header(HttpHeaders.AUTHORIZATION, ownerJwt))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/projects/" + project2 + "/tasks")
                        .header(HttpHeaders.AUTHORIZATION, ownerJwt))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, ownerJwt))
                .andExpect(status().isForbidden());

        // 5. SYSTEM_ADMIN -> Admin overview allowed (200), private foreign project2 tasks blocked (403 Dual-Scope Guard!)
        mockMvc.perform(get("/api/v1/admin/overview")
                        .header(HttpHeaders.AUTHORIZATION, adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalProjects").value(2));
        mockMvc.perform(get("/api/v1/projects/" + project2 + "/tasks")
                        .header(HttpHeaders.AUTHORIZATION, adminJwt))
                .andExpect(status().isForbidden());

        verify(securityAuditService, atLeastOnce()).record(
                eq(adminId),
                eq("PROJECT_ACCESS_DENIED"),
                eq("PROJECT"),
                eq(project2.toString()),
                any(),
                any()
        );
    }

    private static ProjectMember membership(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private String bearer(UUID userId, String username, SystemRole role) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setEmail(username + "@kancrew.vn");
        u.setSystemRole(role);
        return "Bearer " + jwtService.issueAccessToken(u);
    }
}
