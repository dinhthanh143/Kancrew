package com.kancrew.board;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.dto.ColumnResponse;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.ConflictException;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ColumnController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class ColumnControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private ColumnService columnService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesOwnerOnlyMutationsWhileAllowingViewerReadsAndBlockingOutsiders() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, outsiderId)).thenReturn(Optional.empty());
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerId))
                .thenReturn(Optional.of(member(projectId, ownerId, ProjectRole.OWNER)));

        String outsiderToken = bearerToken(outsiderId, "outsider");
        String viewerToken = bearerToken(viewerId, "viewer");
        String memberToken = bearerToken(memberId, "member");
        String ownerToken = bearerToken(ownerId, "owner");

        ColumnResponse col = new ColumnResponse(colId, projectId, "To Do", 0, 5, false, Instant.now());
        when(columnService.listColumns(projectId)).thenReturn(List.of(col));
        when(columnService.createColumn(eq(projectId), any())).thenReturn(col);
        when(columnService.reorderColumns(eq(projectId), any())).thenReturn(List.of(col));

        // Outsider blocked at ProjectAccessFilter -> 403 PROJECT_ACCESS_DENIED
        mockMvc.perform(get("/api/v1/projects/{projectId}/columns", projectId)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        // VIEWER can read, but VIEWER and MEMBER are blocked from mutating columns
        mockMvc.perform(get("/api/v1/projects/{projectId}/columns", projectId)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("To Do"));

        mockMvc.perform(post("/api/v1/projects/{projectId}/columns", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Blocked Col", "wipLimit": 2}
                                """))
                .andExpect(status().isForbidden());

        // OWNER creates column -> 201, invalid WIP -> 400 VALIDATION_ERROR, reorder -> 200, last col delete -> 409
        mockMvc.perform(post("/api/v1/projects/{projectId}/columns", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "To Do", "wipLimit": 5, "isDoneColumn": false}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.wipLimit").value(5));

        mockMvc.perform(post("/api/v1/projects/{projectId}/columns", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "To Do", "wipLimit": 0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));

        mockMvc.perform(patch("/api/v1/projects/{projectId}/columns/reorder", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"columnIds": ["%s"]}
                                """.formatted(colId)))
                .andExpect(status().isOk());

        doThrow(new ConflictException("CANNOT_DELETE_LAST_COLUMN", "Cannot delete last column"))
                .when(columnService).deleteColumn(projectId, colId);
        mockMvc.perform(delete("/api/v1/projects/{projectId}/columns/{columnId}", projectId, colId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CANNOT_DELETE_LAST_COLUMN"));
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
