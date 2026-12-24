package com.kancrew.ai;

import com.kancrew.ai.dto.CopilotActionProposalResponse;
import com.kancrew.ai.dto.CopilotConfirmRequest;
import com.kancrew.ai.dto.CopilotConfirmResponse;
import com.kancrew.ai.dto.CopilotProposeRequest;
import com.kancrew.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/ai/copilot")
public class BoardCopilotController {

    private final BoardCopilotService copilotService;

    public BoardCopilotController(BoardCopilotService copilotService) {
        this.copilotService = copilotService;
    }

    @PostMapping("/propose")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<CopilotActionProposalResponse>> proposeAction(
            @PathVariable UUID projectId,
            @Valid @RequestBody CopilotProposeRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(copilotService.propose(projectId, request)));
    }

    @PostMapping("/confirm")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<CopilotConfirmResponse>> confirmAction(
            @PathVariable UUID projectId,
            @Valid @RequestBody CopilotConfirmRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(copilotService.confirm(projectId, request)));
    }
}
