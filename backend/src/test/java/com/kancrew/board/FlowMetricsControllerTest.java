package com.kancrew.board;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.board.dto.AgingWipTaskItem;
import com.kancrew.board.dto.ColumnCycleTimePoint;
import com.kancrew.board.dto.FlowMetricsResponse;
import com.kancrew.board.dto.FlowMetricsSummary;
import com.kancrew.board.dto.WeeklyThroughputPoint;
import com.kancrew.board.dto.WipAgingBucket;
import com.kancrew.common.FieldErrorDetail;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = FlowMetricsController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class FlowMetricsControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private FlowMetricsService flowMetricsService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesDualScopeRbacAndReturnsFlowMetricsForViewer() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, outsiderId)).thenReturn(Optional.empty());
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, viewerId))
                .thenReturn(Optional.of(member(projectId, viewerId, ProjectRole.VIEWER)));

        String outsiderToken = bearerToken(outsiderId, "outsider");
        String viewerToken = bearerToken(viewerId, "viewer");

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/projects/{projectId}/metrics", projectId))
                .andExpect(status().isUnauthorized());

        // Non-member -> 403 PROJECT_ACCESS_DENIED (Anti-IDOR)
        mockMvc.perform(get("/api/v1/projects/{projectId}/metrics", projectId)
                        .header(HttpHeaders.AUTHORIZATION, outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("PROJECT_ACCESS_DENIED"));

        FlowMetricsResponse payload = new FlowMetricsResponse(
                projectId,
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 12, 24),
                new FlowMetricsSummary(9, 1, 8, 1, 2, 3.2, 3.4, "Doing"),
                List.of(new WeeklyThroughputPoint("2026-12-21", "21/12", 1, 3)),
                List.of(new ColumnCycleTimePoint(colId, "Doing", 2, 3, false, 4, 4.0, 8.0)),
                List.of(
                        new WipAgingBucket("0-3d", "0–3 ngày (Bình thường)", 5, 62.5),
                        new WipAgingBucket("4-7d", "4–7 ngày (Cảnh báo)", 2, 25.0),
                        new WipAgingBucket(">7d", "Trên 7 ngày (Tắc nghẽn)", 1, 12.5)
                ),
                List.of(new AgingWipTaskItem(
                        taskId, "KC-04", "Last Owner Guard", colId, "Doing",
                        "hoangnam", TaskPriority.URGENT, true, 8.0
                ))
        );

        when(flowMetricsService.getProjectFlowMetrics(
                eq(projectId),
                eq(LocalDate.of(2026, 11, 1)),
                eq(LocalDate.of(2026, 12, 24)),
                eq(8)
        )).thenReturn(payload);

        mockMvc.perform(get("/api/v1/projects/{projectId}/metrics", projectId)
                        .param("from", "2026-11-01")
                        .param("to", "2026-12-24")
                        .param("weeks", "8")
                        .header(HttpHeaders.AUTHORIZATION, viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.summary.bottleneckColumnName").value("Doing"))
                .andExpect(jsonPath("$.data.weeklyThroughput[0].completed").value(1))
                .andExpect(jsonPath("$.data.columnCycleTimes[0].avgDays").value(4.0))
                .andExpect(jsonPath("$.data.wipAging[2].bucket").value(">7d"))
                .andExpect(jsonPath("$.data.oldestWipTasks[0].taskKey").value("KC-04"));
    }

    @Test
    void mapsInvalidDateRangeValidationErrorCleanly() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId))
                .thenReturn(Optional.of(member(projectId, memberId, ProjectRole.MEMBER)));
        when(flowMetricsService.getProjectFlowMetrics(eq(projectId), any(), any(), any()))
                .thenThrow(new BadRequestException(
                        "INVALID_DATE_RANGE",
                        "Start date must not be after end date",
                        List.of(new FieldErrorDetail("from", "Start date must be on or before end date", "DateOrder"))
                ));

        mockMvc.perform(get("/api/v1/projects/{projectId}/metrics", projectId)
                        .param("from", "2026-12-25")
                        .param("to", "2026-12-20")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken(memberId, "member")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_DATE_RANGE"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("from"));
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
