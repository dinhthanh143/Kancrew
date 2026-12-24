package com.kancrew.ai;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.ai.dto.StoryBreakdownDraftResponse;
import com.kancrew.ai.dto.StoryBreakdownPreviewResponse;
import com.kancrew.ai.dto.UserStoryResponse;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.TaskPriority;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.ServiceUnavailableException;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = StoryBreakdownController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class StoryBreakdownControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private StoryBreakdownService storyBreakdownService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesRbacKillSwitchAndValidationForStoryBreakdownEndpoints() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, outsiderId)).thenReturn(Optional.empty());
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));

        String outsiderToken = bearerToken(outsiderId, "outsider");
        String viewerToken = bearerToken(viewerId, "viewer");
        String memberToken = bearerToken(memberId, "member");

        // Outsider -> 403 PROJECT_ACCESS_DENIED
        mockMvc.perform(get("/api/v1/projects/{projectId}/stories", projectId)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        // VIEWER can read stories, blocked from preview & confirm
        when(storyBreakdownService.listStories(projectId)).thenReturn(List.of(
                new UserStoryResponse(storyId, projectId, "RBAC Story", "Desc", null, TaskPriority.HIGH, memberId, Instant.now())
        ));
        mockMvc.perform(get("/api/v1/projects/{projectId}/stories", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("RBAC Story"));

        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/breakdown/preview", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customTitle":"Test"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/breakdown/confirm", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tasks":[{"title":"T1","columnId":"%s"}]}
                                """.formatted(colId)))
                .andExpect(status().isForbidden());

        // MEMBER -> preview OK
        when(storyBreakdownService.previewBreakdown(eq(projectId), any())).thenReturn(
                new StoryBreakdownPreviewResponse(
                        projectId,
                        storyId,
                        "RBAC Story",
                        "gemini-2.5-flash",
                        false,
                        false,
                        null,
                        true,
                        List.of(new StoryBreakdownDraftResponse(
                                "ai-1", "Implement RBAC", "Desc", TaskPriority.HIGH,
                                BigDecimal.valueOf(3), colId, memberId, "member"
                        ))
                )
        );

        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/breakdown/preview", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"storyId":"%s"}
                                """.formatted(storyId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.drafts[0].suggestedAssigneeUsername").value("member"));

        // MEMBER -> confirm 201 Created
        when(storyBreakdownService.confirmBreakdown(eq(projectId), any())).thenReturn(List.of(
                new TaskResponse(
                        UUID.randomUUID(), projectId, colId, storyId, memberId, "member", "Member",
                        "KC-10", "Implement RBAC", "Desc", TaskPriority.HIGH,
                        null, BigDecimal.valueOf(3), 0, false, null, true,
                        Instant.now(), null, Instant.now(), Instant.now()
                )
        ));

        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/breakdown/confirm", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"storyId":"%s","tasks":[{"title":"Implement RBAC","columnId":"%s","priority":"HIGH"}]}
                                """.formatted(storyId, colId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data[0].createdByAi").value(true));

        // Kill-Switch ON -> 503 AI_DISABLED
        when(storyBreakdownService.previewBreakdown(eq(projectId), any()))
                .thenThrow(new ServiceUnavailableException("AI_DISABLED", "Kill switch active"));

        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/breakdown/preview", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customTitle":"Test"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI_DISABLED"));

        // Confirm with empty tasks -> 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/breakdown/confirm", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tasks":[]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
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
