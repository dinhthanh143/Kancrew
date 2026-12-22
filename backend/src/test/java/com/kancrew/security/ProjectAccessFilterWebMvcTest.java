package com.kancrew.security;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.config.SecurityConfig;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProjectAccessFilterWebMvcTest.ProjectStubController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        ProjectAccessFilterWebMvcTest.ProjectStubController.class
})
class ProjectAccessFilterWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ProjectMemberRepository projectMemberRepository;

    @MockitoBean
    private SecurityAuditService securityAuditService;

    @RestController
    @RequestMapping("/api/v1/projects")
    static class ProjectStubController {

        @GetMapping
        public ApiResponse<String> listMyProjects() {
            return ApiResponse.ok("ok");
        }

        @GetMapping("/{projectId}/board")
        public ApiResponse<String> getBoard(@PathVariable UUID projectId) {
            return ApiResponse.ok("board:" + projectId);
        }

        @PostMapping("/{projectId}/tasks")
        @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
        public ApiResponse<String> createTask(@PathVariable UUID projectId) {
            return ApiResponse.ok("created:" + projectId);
        }

        @PatchMapping("/{projectId}/settings")
        @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
        public ApiResponse<String> updateSettings(@PathVariable UUID projectId) {
            return ApiResponse.ok("updated:" + projectId);
        }
    }

    @Test
    void rejectsUnauthenticatedRequestsWith401() throws Exception {
        UUID projectId = UUID.randomUUID();
        mockMvc.perform(get("/api/v1/projects/{projectId}/board", projectId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void blocksNonMemberCrossProjectIdorWith403AndAuditsAttempt() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        String token = bearerToken(outsiderId, "outsider", SystemRole.STANDARD_USER);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, outsiderId))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/projects/{projectId}/board", projectId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        verify(securityAuditService).record(
                eq(outsiderId),
                eq("PROJECT_ACCESS_DENIED"),
                eq("PROJECT"),
                eq(projectId.toString()),
                any(),
                any()
        );
    }

    @Test
    void blocksSystemAdminWhoIsNotProjectMemberFromReadingProjectBoard() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        String token = bearerToken(adminId, "sysadmin", SystemRole.SYSTEM_ADMIN);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, adminId))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/projects/{projectId}/board", projectId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));
    }

    @Test
    void enforcesRoleHierarchyForViewerMemberAndOwner() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerId))
                .thenReturn(Optional.of(member(projectId, ownerId, ProjectRole.OWNER)));

        String viewerToken = bearerToken(viewerId, "viewer1", SystemRole.STANDARD_USER);
        String memberToken = bearerToken(memberId, "member1", SystemRole.STANDARD_USER);
        String ownerToken = bearerToken(ownerId, "owner1", SystemRole.STANDARD_USER);

        // VIEWER can view board, cannot create task or edit settings
        mockMvc.perform(get("/api/v1/projects/{projectId}/board", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/projects/{projectId}/settings", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isForbidden());

        // MEMBER can create task, cannot edit settings
        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/projects/{projectId}/settings", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isForbidden());

        // OWNER can edit settings
        mockMvc.perform(patch("/api/v1/projects/{projectId}/settings", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk());
    }

    @Test
    void allowsAuthenticatedAccessToCollectionEndpointAndRejectsInvalidProjectUuidCleanly() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = bearerToken(userId, "normaluser", SystemRole.STANDARD_USER);

        mockMvc.perform(get("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("ok"));

        mockMvc.perform(get("/api/v1/projects/not-a-uuid/board")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"));
    }

    private String bearerToken(UUID userId, String username, SystemRole role) {
        User user = new User();
        user.setId(userId);
        user.setUsername(username);
        user.setSystemRole(role);
        return "Bearer " + jwtService.issueAccessToken(user);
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
