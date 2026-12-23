package com.kancrew.board;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.dto.ActivityLogResponse;
import com.kancrew.board.dto.CommentResponse;
import com.kancrew.board.dto.MyTaskResponse;
import com.kancrew.board.dto.SubtaskResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.PageResponse;
import com.kancrew.common.TraceIdFilter;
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

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {TaskCollaborationController.class, MyTasksController.class})
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class CollaborationAndMyTasksControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private SubtaskService subtaskService;
    @MockitoBean private CommentService commentService;
    @MockitoBean private ActivityLogService activityLogService;
    @MockitoBean private MyTasksService myTasksService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesRbacOnSubtasksCommentsActivitiesAndServesMyTasks() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));

        String viewerToken = bearerToken(viewerId, "viewer");
        String memberToken = bearerToken(memberId, "member");

        // VIEWER blocked from adding subtasks or comments -> 403
        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks/{taskId}/subtasks", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Subtask 1"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks/{taskId}/comments", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content": "Hello @member"}
                                """))
                .andExpect(status().isForbidden());

        // VIEWER can read activities
        when(activityLogService.listProjectActivities(projectId, 0, 20))
                .thenReturn(new PageResponse<>(
                        List.of(new ActivityLogResponse(
                                UUID.randomUUID(), projectId, taskId, memberId, "member",
                                ActivityActorType.USER, "TASK_CREATED", Map.of(), Instant.now()
                        )),
                        0, 20, 1, 1, true, true, false, false
                ));
        mockMvc.perform(get("/api/v1/projects/{projectId}/activities", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].action").value("TASK_CREATED"));

        // MEMBER creates subtask & comment -> 201
        when(subtaskService.createSubtask(eq(projectId), eq(taskId), eq(memberId), any()))
                .thenReturn(new SubtaskResponse(UUID.randomUUID(), taskId, "Subtask 1", false, 0, Instant.now()));
        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks/{taskId}/subtasks", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Subtask 1"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Subtask 1"));

        when(commentService.addComment(eq(projectId), eq(taskId), eq(memberId), any()))
                .thenReturn(new CommentResponse(
                        UUID.randomUUID(), taskId, memberId, "member", "Member",
                        "Ping @dinhthanh", List.of("dinhthanh"), Instant.now()
                ));
        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks/{taskId}/comments", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content": "Ping @dinhthanh"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.mentionedUsernames[0]").value("dinhthanh"));

        // Authenticated /api/v1/my-tasks
        when(myTasksService.listMyTasks(eq(memberId), eq("ALL"), eq(null), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(
                        List.of(new MyTaskResponse(
                                taskId, projectId, "Kancrew", "KC", UUID.randomUUID(), "Doing", false,
                                "KC-01", "My Task", TaskPriority.HIGH, null, null, false, null,
                                Instant.now(), null
                        )),
                        0, 20, 1, 1, true, true, false, false
                ));
        mockMvc.perform(get("/api/v1/my-tasks")
                        .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].taskKey").value("KC-01"));

        mockMvc.perform(get("/api/v1/my-tasks"))
                .andExpect(status().isUnauthorized());
    }

    private String bearerToken(UUID userId, String username) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setSystemRole(SystemRole.STANDARD_USER);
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
