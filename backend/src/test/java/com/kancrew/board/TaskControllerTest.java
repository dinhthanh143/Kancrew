package com.kancrew.board;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.BadRequestException;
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

@WebMvcTest(controllers = TaskController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class TaskControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private TaskService taskService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesViewerReadOnlyAndAllowsMemberTaskMutations() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, outsiderId)).thenReturn(Optional.empty());
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));

        String outsiderToken = bearerToken(outsiderId, "outsider");
        String viewerToken = bearerToken(viewerId, "viewer");
        String memberToken = bearerToken(memberId, "member");

        TaskResponse task = new TaskResponse(
                taskId, projectId, colId, null, memberId, "member", "Member",
                "KC-01", "Implement Kanban", "Desc", TaskPriority.HIGH,
                null, null, 0, false, null, false,
                Instant.now(), null, Instant.now(), Instant.now()
        );
        when(taskService.listTasks(eq(projectId), any())).thenReturn(List.of(task));
        when(taskService.createTask(eq(projectId), any())).thenReturn(task);
        when(taskService.moveTask(eq(projectId), eq(taskId), any())).thenReturn(task);

        // Outsider blocked at ProjectAccessFilter -> 403 PROJECT_ACCESS_DENIED
        mockMvc.perform(get("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        // VIEWER can read, blocked from create/update/move/delete
        mockMvc.perform(get("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].taskKey").value("KC-01"));

        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"columnId": "%s", "title": "Blocked Attempt"}
                                """.formatted(colId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/projects/{projectId}/tasks/{taskId}/move", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetColumnId": "%s", "targetPosition": 0}
                                """.formatted(colId)))
                .andExpect(status().isForbidden());

        // MEMBER creates, moves, deletes -> 201 / 200, and blank title -> 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"columnId": "%s", "title": "Implement Kanban", "priority": "HIGH"}
                                """.formatted(colId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.taskKey").value("KC-01"));

        mockMvc.perform(post("/api/v1/projects/{projectId}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"columnId": "%s", "title": "  "}
                                """.formatted(colId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(patch("/api/v1/projects/{projectId}/tasks/{taskId}/move", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetColumnId": "%s", "targetPosition": 0}
                                """.formatted(colId)))
                .andExpect(status().isOk());

        when(taskService.updateTask(eq(projectId), eq(taskId), any()))
                .thenThrow(new BadRequestException("BLOCKED_REASON_REQUIRED", "Blocked reason required"));
        mockMvc.perform(patch("/api/v1/projects/{projectId}/tasks/{taskId}", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"isBlocked": true, "blockedReason": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("BLOCKED_REASON_REQUIRED"));

        mockMvc.perform(delete("/api/v1/projects/{projectId}/tasks/{taskId}", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isOk());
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
