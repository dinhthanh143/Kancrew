package com.kancrew.board;

import com.kancrew.board.dto.CreateSubtaskRequest;
import com.kancrew.board.dto.ReorderSubtasksRequest;
import com.kancrew.board.dto.SubtaskResponse;
import com.kancrew.board.dto.UpdateSubtaskRequest;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SubtaskService {

    private final SubtaskRepository subtaskRepository;
    private final TaskRepository taskRepository;
    private final ActivityLogService activityLogService;
    private final ProjectAccessGuard projectAccessGuard;

    public SubtaskService(
            SubtaskRepository subtaskRepository,
            TaskRepository taskRepository,
            ActivityLogService activityLogService,
            ProjectAccessGuard projectAccessGuard
    ) {
        this.subtaskRepository = subtaskRepository;
        this.taskRepository = taskRepository;
        this.activityLogService = activityLogService;
        this.projectAccessGuard = projectAccessGuard;
    }

    @Transactional(readOnly = true)
    public List<SubtaskResponse> listSubtasks(UUID projectId, UUID taskId) {
        projectAccessGuard.requireMembership(projectId);
        verifyTaskInProject(projectId, taskId);
        return subtaskRepository.findByTaskIdOrderByPositionAsc(taskId).stream()
                .map(SubtaskResponse::from)
                .toList();
    }

    @Transactional
    public SubtaskResponse createSubtask(UUID projectId, UUID taskId, UUID actorUserId, CreateSubtaskRequest request) {
        projectAccessGuard.requireEditor(projectId);
        verifyTaskInProject(projectId, taskId);

        String title = normalizeAndValidateTitle(request.title());
        List<Subtask> existing = subtaskRepository.findByTaskIdOrderByPositionAsc(taskId);
        int nextPos = existing.isEmpty() ? 0 : existing.get(existing.size() - 1).getPosition() + 1;

        Subtask subtask = new Subtask();
        subtask.setTaskId(taskId);
        subtask.setTitle(title);
        subtask.setCompleted(false);
        subtask.setPosition(nextPos);
        Subtask saved = subtaskRepository.save(subtask);

        activityLogService.record(
                projectId,
                taskId,
                actorUserId,
                ActivityActorType.USER,
                "SUBTASK_CREATED",
                Map.of("title", saved.getTitle())
        );

        return SubtaskResponse.from(saved);
    }

    @Transactional
    public SubtaskResponse updateSubtask(UUID projectId, UUID taskId, UUID subtaskId, UpdateSubtaskRequest request) {
        projectAccessGuard.requireEditor(projectId);
        verifyTaskInProject(projectId, taskId);

        Subtask subtask = subtaskRepository.findByIdAndTaskId(subtaskId, taskId)
                .orElseThrow(() -> new ResourceNotFoundException("SUBTASK_NOT_FOUND", "Subtask not found"));

        if (request.title() != null) {
            subtask.setTitle(normalizeAndValidateTitle(request.title()));
        }
        if (request.isCompleted() != null) {
            subtask.setCompleted(request.isCompleted());
        }
        return SubtaskResponse.from(subtaskRepository.save(subtask));
    }

    @Transactional
    public List<SubtaskResponse> reorderSubtasks(UUID projectId, UUID taskId, ReorderSubtasksRequest request) {
        projectAccessGuard.requireEditor(projectId);
        verifyTaskInProject(projectId, taskId);

        List<Subtask> existing = subtaskRepository.findByTaskIdOrderByPositionAsc(taskId);
        List<UUID> requestedIds = request.subtaskIds();
        Set<UUID> uniqueRequested = new HashSet<>(requestedIds);

        if (requestedIds.size() != existing.size() || uniqueRequested.size() != existing.size()) {
            throw new BadRequestException(
                    "INVALID_SUBTASK_REORDER",
                    "Subtask order must include all subtasks of this task exactly once"
            );
        }

        Map<UUID, Subtask> byId = existing.stream().collect(Collectors.toMap(Subtask::getId, Function.identity()));
        if (!byId.keySet().equals(uniqueRequested)) {
            throw new BadRequestException(
                    "INVALID_SUBTASK_REORDER",
                    "Subtask order contains subtasks that do not belong to this task"
            );
        }

        List<Subtask> reordered = new ArrayList<>(existing.size());
        for (int i = 0; i < requestedIds.size(); i++) {
            Subtask s = byId.get(requestedIds.get(i));
            s.setPosition(i);
            reordered.add(s);
        }
        return subtaskRepository.saveAll(reordered).stream().map(SubtaskResponse::from).toList();
    }

    @Transactional
    public void deleteSubtask(UUID projectId, UUID taskId, UUID subtaskId) {
        projectAccessGuard.requireEditor(projectId);
        verifyTaskInProject(projectId, taskId);

        Subtask target = subtaskRepository.findByIdAndTaskId(subtaskId, taskId)
                .orElseThrow(() -> new ResourceNotFoundException("SUBTASK_NOT_FOUND", "Subtask not found"));
        subtaskRepository.delete(target);

        List<Subtask> remaining = subtaskRepository.findByTaskIdOrderByPositionAsc(taskId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setPosition(i);
        }
        if (!remaining.isEmpty()) {
            subtaskRepository.saveAll(remaining);
        }
    }

    private void verifyTaskInProject(UUID projectId, UUID taskId) {
        taskRepository.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("TASK_NOT_FOUND", "Task not found"));
    }

    private String normalizeAndValidateTitle(String rawTitle) {
        String trimmed = rawTitle == null ? "" : rawTitle.trim();
        if (trimmed.isEmpty() || trimmed.length() > 255) {
            throw new BadRequestException("INVALID_SUBTASK_TITLE", "Subtask title must be between 1 and 255 characters");
        }
        return trimmed;
    }
}
