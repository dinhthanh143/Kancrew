package com.kancrew.ai;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.ai.dto.CopilotActionProposalResponse;
import com.kancrew.ai.dto.CopilotConfirmResponse;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.TaskPriority;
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

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = BoardCopilotController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class BoardCopilotControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private BoardCopilotService copilotService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesViewerBlockedOnConfirmAndSupportsProposeAndKillSwitch() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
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
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/copilot/propose", projectId)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Tóm tắt tiến độ"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        // VIEWER can call /propose for QUERY_SUMMARY
        when(copilotService.propose(eq(projectId), any())).thenReturn(
                new CopilotActionProposalResponse(
                        projectId, CopilotActionType.QUERY_SUMMARY, "Board có 9 task.",
                        false, true, false, null,
                        null, null, null, null, TaskPriority.MEDIUM,
                        null, null, null, null, null
                )
        );
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/copilot/propose", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Tóm tắt tiến độ"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.actionType").value("QUERY_SUMMARY"));

        // VIEWER strictly blocked on /confirm -> 403 FORBIDDEN
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/copilot/confirm", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionType":"CREATE_TASK","title":"Hack","targetColumnId":"%s"}
                                """.formatted(colId)))
                .andExpect(status().isForbidden());

        // MEMBER -> /confirm OK
        when(copilotService.confirm(eq(projectId), any())).thenReturn(
                new CopilotConfirmResponse(projectId, CopilotActionType.CREATE_TASK, "Đã tạo task", null)
        );
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/copilot/confirm", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionType":"CREATE_TASK","title":"Valid","targetColumnId":"%s"}
                                """.formatted(colId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.actionType").value("CREATE_TASK"));

        // Kill-Switch -> 503 AI_DISABLED
        doThrow(new ServiceUnavailableException("AI_DISABLED", "Kill switch active"))
                .when(copilotService).propose(eq(projectId), any());
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/copilot/propose", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Tạo task mới"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI_DISABLED"));

        // Blank message -> 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/v1/projects/{projectId}/ai/copilot/propose", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"   "}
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
