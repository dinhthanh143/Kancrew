package com.kancrew.board;

import com.kancrew.board.dto.CreateTaskRequest;
import com.kancrew.board.dto.MoveTaskRequest;
import com.kancrew.board.dto.TaskFilterParams;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.board.dto.UpdateTaskRequest;
import com.kancrew.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/projects/{projectId}/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<TaskResponse>>> listTasks(
            @PathVariable UUID projectId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String assignee,
            @RequestParam(required = false) UUID columnId,
            @RequestParam(required = false) TaskPriority priority,
            @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false) Boolean blocked
    ) {
        TaskFilterParams filter = new TaskFilterParams(q, assignee, columnId, priority, overdue, blocked);
        return ResponseEntity.ok(ApiResponse.ok(taskService.listTasks(projectId, filter)));
    }

    @GetMapping("/{taskId}")
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<TaskResponse>> getTask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.getTask(projectId, taskId)));
    }

    @PostMapping
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<TaskResponse>> createTask(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateTaskRequest request
    ) {
        TaskResponse created = taskService.createTask(projectId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PatchMapping("/{taskId}")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<TaskResponse>> updateTask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @Valid @RequestBody UpdateTaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.updateTask(projectId, taskId, request)));
    }

    @PatchMapping("/{taskId}/move")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<TaskResponse>> moveTask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId,
            @Valid @RequestBody MoveTaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.moveTask(projectId, taskId, request)));
    }

    @DeleteMapping("/{taskId}")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<Void>> deleteTask(
            @PathVariable UUID projectId,
            @PathVariable UUID taskId
    ) {
        taskService.deleteTask(projectId, taskId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
