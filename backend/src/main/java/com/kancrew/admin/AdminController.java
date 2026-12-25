package com.kancrew.admin;

import com.kancrew.admin.dto.AdminAiKillSwitchResponse;
import com.kancrew.admin.dto.AdminAiSummaryResponse;
import com.kancrew.admin.dto.AdminAiUsageLogResponse;
import com.kancrew.admin.dto.AdminAuditLogResponse;
import com.kancrew.admin.dto.AdminOverviewResponse;
import com.kancrew.admin.dto.AdminProjectMetadataResponse;
import com.kancrew.admin.dto.AdminUserResponse;
import com.kancrew.admin.dto.UpdateKillSwitchRequest;
import com.kancrew.admin.dto.UpdateProjectAiConfigRequest;
import com.kancrew.admin.dto.UpdateUserRoleRequest;
import com.kancrew.admin.dto.UpdateUserStatusRequest;
import com.kancrew.ai.AiFeature;
import com.kancrew.ai.AiUsageStatus;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.UserStatus;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.PageResponse;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.AuthenticatedUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SYSTEM_ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<AdminOverviewResponse>> getOverview() {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getOverview()));
    }

    @GetMapping("/ai/kill-switch")
    public ResponseEntity<ApiResponse<AdminAiKillSwitchResponse>> getKillSwitch() {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getKillSwitchStatus()));
    }

    @PatchMapping("/ai/kill-switch")
    public ResponseEntity<ApiResponse<AdminAiKillSwitchResponse>> updateKillSwitch(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateKillSwitchRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.updateKillSwitch(principal.userId(), request, extractIp(httpRequest))
        ));
    }

    @GetMapping("/ai/logs")
    public ResponseEntity<ApiResponse<PageResponse<AdminAiUsageLogResponse>>> listAiLogs(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) AiUsageStatus status,
            @RequestParam(required = false) AiFeature feature,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.listAiLogs(projectId, status, feature, from, to, page, size)
        ));
    }

    @GetMapping("/ai/summary")
    public ResponseEntity<ApiResponse<AdminAiSummaryResponse>> getAiSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        return ResponseEntity.ok(ApiResponse.ok(adminService.getAiSummary(from, to)));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<PageResponse<AdminUserResponse>>> listUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) SystemRole systemRole,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.listUsers(q, status, systemRole, page, size)
        ));
    }

    @PatchMapping("/users/{userId}/status")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateUserStatus(
            @PathVariable UUID userId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateUserStatusRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.updateUserStatus(principal.userId(), userId, request, extractIp(httpRequest))
        ));
    }

    @PatchMapping("/users/{userId}/role")
    public ResponseEntity<ApiResponse<AdminUserResponse>> updateUserRole(
            @PathVariable UUID userId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateUserRoleRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.updateUserRole(principal.userId(), userId, request, extractIp(httpRequest))
        ));
    }

    @GetMapping("/projects")
    public ResponseEntity<ApiResponse<PageResponse<AdminProjectMetadataResponse>>> listProjects(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ProjectStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.listProjectsMetadata(q, status, page, size)
        ));
    }

    @PatchMapping("/projects/{projectId}/ai-config")
    public ResponseEntity<ApiResponse<AdminProjectMetadataResponse>> updateProjectAiConfig(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateProjectAiConfigRequest request,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.updateProjectAiConfig(principal.userId(), projectId, request, extractIp(httpRequest))
        ));
    }

    @PostMapping("/projects/{projectId}/archive")
    public ResponseEntity<ApiResponse<AdminProjectMetadataResponse>> archiveProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.setProjectStatus(principal.userId(), projectId, ProjectStatus.ARCHIVED, extractIp(httpRequest))
        ));
    }

    @PostMapping("/projects/{projectId}/restore")
    public ResponseEntity<ApiResponse<AdminProjectMetadataResponse>> restoreProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            HttpServletRequest httpRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.setProjectStatus(principal.userId(), projectId, ProjectStatus.ACTIVE, extractIp(httpRequest))
        ));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<ApiResponse<PageResponse<AdminAuditLogResponse>>> listAuditLogs(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) UUID actorUserId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                adminService.listAuditLogs(action, actorUserId, from, to, page, size)
        ));
    }

    private static String extractIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            return first.length() <= 45 ? first : first.substring(0, 45);
        }
        String remote = request.getRemoteAddr();
        return remote != null && remote.length() <= 45 ? remote : null;
    }
}
