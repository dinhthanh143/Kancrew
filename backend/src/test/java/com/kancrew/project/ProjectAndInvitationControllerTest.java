package com.kancrew.project;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.config.SecurityConfig;
import com.kancrew.project.dto.InvitationDispatchResponse;
import com.kancrew.project.dto.InvitationPreviewResponse;
import com.kancrew.project.dto.ProjectResponse;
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

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {ProjectController.class, InvitationController.class})
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class ProjectAndInvitationControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private ProjectService projectService;
    @MockitoBean private ProjectMemberService projectMemberService;
    @MockitoBean private ProjectInvitationService projectInvitationService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void createAndListProjectsWorkAndValidateInput() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = bearerToken(userId, "dinhthanh", SystemRole.STANDARD_USER);

        ProjectResponse res = new ProjectResponse(
                UUID.randomUUID(), "KC", "Kancrew", "Desc", userId,
                true, true, 100000, 0L, true,
                ProjectStatus.ACTIVE, ProjectRole.OWNER, 1L, 0L, 0L, 0L, Instant.now()
        );
        when(projectService.createProject(eq(userId), any())).thenReturn(res);
        when(projectService.listMyProjects(eq(userId), eq(null))).thenReturn(List.of(res));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Kancrew", "keyPrefix": "KC", "description": "Desc"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.keyPrefix").value("KC"));

        mockMvc.perform(post("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "  "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/projects")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Kancrew"));
    }

    @Test
    void inviteAndRoleChangeEnforceOwnerRbacAndLastOwner409() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerId))
                .thenReturn(Optional.of(member(projectId, ownerId, ProjectRole.OWNER)));

        String viewerToken = bearerToken(viewerId, "viewer", SystemRole.STANDARD_USER);
        String ownerToken = bearerToken(ownerId, "owner", SystemRole.STANDARD_USER);

        // VIEWER blocked from inviting
        mockMvc.perform(post("/api/v1/projects/{projectId}/invitations", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier": "@minhanh", "role": "MEMBER"}
                                """))
                .andExpect(status().isForbidden());

        when(projectInvitationService.inviteByIdentifier(eq(projectId), eq(ownerId), any()))
                .thenReturn(new InvitationDispatchResponse(1, "Lời mời đã được ghi nhận."));

        mockMvc.perform(post("/api/v1/projects/{projectId}/invitations", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier": "@minhanh", "role": "MEMBER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.processedCount").value(1));

        when(projectMemberService.updateMemberRole(eq(projectId), eq(ownerId), eq(ownerId), any()))
                .thenThrow(new ConflictException("LAST_OWNER_CANNOT_BE_DEMOTED", "Cannot demote last owner"));

        mockMvc.perform(patch("/api/v1/projects/{projectId}/members/{userId}/role", projectId, ownerId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role": "MEMBER"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("LAST_OWNER_CANNOT_BE_DEMOTED"));

        mockMvc.perform(delete("/api/v1/projects/{projectId}/members/{userId}", projectId, viewerId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk());
    }

    @Test
    void invitationPreviewIsPublicAndAcceptRequiresAuth() throws Exception {
        UUID inviteId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();
        when(projectInvitationService.previewByToken("tok-123"))
                .thenReturn(new InvitationPreviewResponse(
                        inviteId, projectId, "Kancrew", "dinhthanh",
                        "anh.nm@kancrew.vn", "minhanh", ProjectRole.MEMBER,
                        InvitationStatus.PENDING, Instant.now().plusSeconds(3600)
                ));

        mockMvc.perform(get("/api/v1/invitations/preview").param("token", "tok-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.projectName").value("Kancrew"));

        mockMvc.perform(post("/api/v1/invitations/accept")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token": "tok-123"}
                                """))
                .andExpect(status().isUnauthorized());

        String token = bearerToken(UUID.randomUUID(), "minhanh", SystemRole.STANDARD_USER);
        mockMvc.perform(post("/api/v1/invitations/{invitationId}/accept", inviteId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk());
    }

    private String bearerToken(UUID userId, String username, SystemRole role) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setSystemRole(role);
        return "Bearer " + jwtService.issueAccessToken(u);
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
