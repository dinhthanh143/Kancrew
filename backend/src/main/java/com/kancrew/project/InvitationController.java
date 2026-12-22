package com.kancrew.project;

import com.kancrew.common.ApiResponse;
import com.kancrew.project.dto.AcceptInvitationRequest;
import com.kancrew.project.dto.InvitationPreviewResponse;
import com.kancrew.project.dto.ProjectInvitationSummaryResponse;
import com.kancrew.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/invitations")
public class InvitationController {

    private final ProjectInvitationService projectInvitationService;

    public InvitationController(ProjectInvitationService projectInvitationService) {
        this.projectInvitationService = projectInvitationService;
    }

    @GetMapping("/preview")
    public ResponseEntity<ApiResponse<InvitationPreviewResponse>> previewInvitation(@RequestParam String token) {
        return ResponseEntity.ok(ApiResponse.ok(projectInvitationService.previewByToken(token)));
    }

    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<List<ProjectInvitationSummaryResponse>>> listPending(
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(projectInvitationService.listMyPendingInvitations(principal.userId())));
    }

    @PostMapping("/accept")
    public ResponseEntity<ApiResponse<Void>> acceptByToken(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody AcceptInvitationRequest request
    ) {
        projectInvitationService.acceptByToken(principal.userId(), request.token());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @PostMapping("/{invitationId}/accept")
    public ResponseEntity<ApiResponse<Void>> acceptById(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID invitationId
    ) {
        projectInvitationService.acceptById(principal.userId(), invitationId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
