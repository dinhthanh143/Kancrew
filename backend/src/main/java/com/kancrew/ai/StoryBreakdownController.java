package com.kancrew.ai;

import com.kancrew.ai.dto.CreateUserStoryRequest;
import com.kancrew.ai.dto.StoryBreakdownConfirmRequest;
import com.kancrew.ai.dto.StoryBreakdownPreviewRequest;
import com.kancrew.ai.dto.StoryBreakdownPreviewResponse;
import com.kancrew.ai.dto.UserStoryResponse;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class StoryBreakdownController {

    private final StoryBreakdownService storyBreakdownService;

    public StoryBreakdownController(StoryBreakdownService storyBreakdownService) {
        this.storyBreakdownService = storyBreakdownService;
    }

    @GetMapping("/stories")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<UserStoryResponse>>> listStories(@PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(storyBreakdownService.listStories(projectId)));
    }

    @PostMapping("/stories")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<UserStoryResponse>> createStory(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateUserStoryRequest request
    ) {
        UserStoryResponse created = storyBreakdownService.createStory(projectId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PostMapping("/ai/breakdown/preview")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<StoryBreakdownPreviewResponse>> previewBreakdown(
            @PathVariable UUID projectId,
            @Valid @RequestBody StoryBreakdownPreviewRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(storyBreakdownService.previewBreakdown(projectId, request)));
    }

    @PostMapping("/ai/breakdown/confirm")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<List<TaskResponse>>> confirmBreakdown(
            @PathVariable UUID projectId,
            @Valid @RequestBody StoryBreakdownConfirmRequest request
    ) {
        List<TaskResponse> created = storyBreakdownService.confirmBreakdown(projectId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }
}
