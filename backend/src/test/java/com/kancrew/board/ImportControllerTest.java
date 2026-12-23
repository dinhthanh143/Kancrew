package com.kancrew.board;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.dto.ImportCommitResponse;
import com.kancrew.board.dto.ImportPreviewColumn;
import com.kancrew.board.dto.ImportPreviewResponse;
import com.kancrew.board.dto.ImportPreviewRow;
import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.common.GlobalExceptionHandler;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ImportController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class ImportControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private ImportService importService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesOwnerOnlyRbacForImportPreviewAndCommit() throws Exception {
        UUID projectId = UUID.randomUUID();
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

        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "board.csv", "text/csv", "Title,Column\nTask A,To Do\n".getBytes(StandardCharsets.UTF_8)
        );

        // Outsider -> 403 PROJECT_ACCESS_DENIED
        mockMvc.perform(multipart("/api/v1/projects/{projectId}/import/preview", projectId)
                        .file(csvFile)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        // VIEWER & MEMBER -> 403 FORBIDDEN (OWNER only)
        mockMvc.perform(multipart("/api/v1/projects/{projectId}/import/preview", projectId)
                        .file(csvFile)
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/projects/{projectId}/import/commit", projectId)
                        .header(HttpHeaders.AUTHORIZATION, memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"CSV","columns":[],"tasks":[{"title":"T1","columnName":"To Do"}]}
                                """))
                .andExpect(status().isForbidden());

        // OWNER -> 200 preview & commit
        ImportPreviewResponse previewPayload = new ImportPreviewResponse(
                projectId,
                ImportSourceType.CSV,
                "board.csv",
                csvFile.getSize(),
                List.of("Title", "Column"),
                null,
                1,
                1,
                0,
                0,
                0,
                List.of(new ImportPreviewColumn("To Do", true, false, 1)),
                List.of(new ImportPreviewRow(2, "Task A", "To Do", null, TaskPriority.MEDIUM, null, null, null, List.of(), true, false, List.of()))
        );
        when(importService.previewImport(eq(projectId), any(), eq(null), eq(null))).thenReturn(previewPayload);

        mockMvc.perform(multipart("/api/v1/projects/{projectId}/import/preview", projectId)
                        .file(csvFile)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.validRows").value(1));

        ImportCommitResponse commitPayload = new ImportCommitResponse(
                projectId, ImportSourceType.CSV, 0, 1, 0, List.of("KC-10"), List.of(), List.of()
        );
        when(importService.commitImport(eq(projectId), any())).thenReturn(commitPayload);

        mockMvc.perform(post("/api/v1/projects/{projectId}/import/commit", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"CSV","columns":[],"tasks":[{"title":"Task A","columnName":"To Do"}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tasksCreated").value(1))
                .andExpect(jsonPath("$.data.createdTaskKeys[0]").value("KC-10"));

        // Validation error: missing file part -> 400 MISSING_UPLOAD_PART
        mockMvc.perform(multipart("/api/v1/projects/{projectId}/import/preview", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MISSING_UPLOAD_PART"));

        // Validation error: empty tasks array on commit -> 400 VALIDATION_ERROR
        mockMvc.perform(post("/api/v1/projects/{projectId}/import/commit", projectId)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"CSV","columns":[],"tasks":[]}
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
