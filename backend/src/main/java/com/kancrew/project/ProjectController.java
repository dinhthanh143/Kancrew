package com.kancrew.project;

import com.kancrew.common.ApiResponse;
import com.kancrew.project.dto.CreateProjectRequest;
import com.kancrew.project.dto.CrewPresetInviteRequest;
import com.kancrew.project.dto.InvitationDispatchResponse;
import com.kancrew.project.dto.InviteMemberRequest;
import com.kancrew.project.dto.ProjectInvitationSummaryResponse;
import com.kancrew.project.dto.ProjectMemberResponse;
import com.kancrew.project.dto.ProjectResponse;
import com.kancrew.project.dto.UpdateMemberRoleRequest;
import com.kancrew.project.dto.UpdateProjectRequest;
import com.kancrew.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectMemberService projectMemberService;
    private final ProjectInvitationService projectInvitationService;

    public ProjectController(
            ProjectService projectService,
            ProjectMemberService projectMemberService,
            ProjectInvitationService projectInvitationService
    ) {
        this.projectService = projectService;
        this.projectMemberService = projectMemberService;
        this.projectInvitationService = projectInvitationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProjectResponse>>> listMyProjects(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) ProjectStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(projectService.listMyProjects(principal.userId(), status)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProjectResponse>> createProject(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateProjectRequest request
    ) {
        ProjectResponse created = projectService.createProject(principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @GetMapping("/{projectId}")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<ProjectResponse>> getProject(@PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(projectService.getProject(projectId)));
    }

    @PatchMapping("/{projectId}")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ProjectResponse>> updateProject(
            @PathVariable UUID projectId,
            @Valid @RequestBody UpdateProjectRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(projectService.updateProject(projectId, request)));
    }

    @PostMapping("/{projectId}/archive")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ProjectResponse>> archiveProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(projectService.archiveProject(projectId, principal.userId())));
    }

    @PostMapping("/{projectId}/restore")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ProjectResponse>> restoreProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(projectService.restoreProject(projectId, principal.userId())));
    }

    @GetMapping("/{projectId}/members")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<ProjectMemberResponse>>> listMembers(@PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(projectMemberService.listMembers(projectId)));
    }

    @PatchMapping("/{projectId}/members/{targetUserId}/role")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ProjectMemberResponse>> updateMemberRole(
            @PathVariable UUID projectId,
            @PathVariable UUID targetUserId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UpdateMemberRoleRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                projectMemberService.updateMemberRole(projectId, principal.userId(), targetUserId, request)
        ));
    }

    @DeleteMapping("/{projectId}/members/{targetUserId}")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<Void>> removeMember(
            @PathVariable UUID projectId,
            @PathVariable UUID targetUserId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        projectMemberService.removeMember(projectId, principal.userId(), targetUserId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/{projectId}/leave")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<Void>> leaveProject(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        projectMemberService.removeMember(projectId, principal.userId(), principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/{projectId}/invitations")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<List<ProjectInvitationSummaryResponse>>> listInvitations(
            @PathVariable UUID projectId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(projectInvitationService.listProjectInvitations(projectId)));
    }

    @PostMapping("/{projectId}/invitations")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<InvitationDispatchResponse>> inviteMember(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody InviteMemberRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                projectInvitationService.inviteByIdentifier(projectId, principal.userId(), request)
        ));
    }

    @PostMapping("/{projectId}/invitations/crew-preset")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<InvitationDispatchResponse>> inviteCrewPreset(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CrewPresetInviteRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                projectInvitationService.inviteCrewPreset(projectId, principal.userId(), request)
        ));
    }

    @DeleteMapping("/{projectId}/invitations/{invitationId}")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<Void>> revokeInvitation(
            @PathVariable UUID projectId,
            @PathVariable UUID invitationId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        projectInvitationService.revokeInvitation(projectId, principal.userId(), invitationId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
