package com.kancrew.board;

import com.kancrew.board.dto.ActivityLogResponse;
import com.kancrew.board.dto.CommentResponse;
import com.kancrew.board.dto.CreateCommentRequest;
import com.kancrew.board.dto.CreateSubtaskRequest;
import com.kancrew.board.dto.ReorderSubtasksRequest;
import com.kancrew.board.dto.SubtaskResponse;
import com.kancrew.board.dto.UpdateSubtaskRequest;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.PageResponse;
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
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class TaskCollaborationController {

    private final SubtaskService subtaskService;
    private final CommentService commentService;
    private final ActivityLogService activityLogService;

    public TaskCollaborationController(
            SubtaskService subtaskService,
            CommentService commentService,
            ActivityLogService activityLogService
    ) {
        this.subtaskService = subtaskService;
        this.commentService = commentService;
        this.activityLogService = activityLogService;
    }

    @GetMapping("/tasks/{taskId}/subtasks")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<SubtaskResponse>>> listSubtasks(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(subtaskService.listSubtasks(projectId, taskId)));
    }

    @PostMapping("/tasks/{taskId}/subtasks")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<SubtaskResponse>> createSubtask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateSubtaskRequest request
    ) {
        SubtaskResponse created = subtaskService.createSubtask(projectId, taskId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PatchMapping("/tasks/{taskId}/subtasks/{subtaskId}")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<SubtaskResponse>> updateSubtask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId,
            @Valid @RequestBody UpdateSubtaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                subtaskService.updateSubtask(projectId, taskId, subtaskId, request)
        ));
    }

    @RequestMapping(value = "/tasks/{taskId}/subtasks/reorder", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<List<SubtaskResponse>>> reorderSubtasks(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @Valid @RequestBody ReorderSubtasksRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(subtaskService.reorderSubtasks(projectId, taskId, request)));
    }

    @DeleteMapping("/tasks/{taskId}/subtasks/{subtaskId}")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<Void>> deleteSubtask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @PathVariable UUID subtaskId
    ) {
        subtaskService.deleteSubtask(projectId, taskId, subtaskId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    @GetMapping("/tasks/{taskId}/comments")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<CommentResponse>>> listComments(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(commentService.listComments(projectId, taskId)));
    }

    @PostMapping("/tasks/{taskId}/comments")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<CommentResponse>> addComment(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateCommentRequest request
    ) {
        CommentResponse created = commentService.addComment(projectId, taskId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @GetMapping("/activities")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<PageResponse<ActivityLogResponse>>> listProjectActivities(
            @PathVariable UUID projectId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(activityLogService.listProjectActivities(projectId, page, size)));
    }

    @GetMapping("/tasks/{taskId}/activities")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<ActivityLogResponse>>> listTaskActivities(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(activityLogService.listTaskActivities(projectId, taskId)));
    }
}
