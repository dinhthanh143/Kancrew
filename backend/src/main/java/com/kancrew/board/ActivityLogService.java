package com.kancrew.board;

import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.dto.ActivityLogResponse;
import com.kancrew.common.PageResponse;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final ProjectAccessGuard projectAccessGuard;

    public ActivityLogService(
            ActivityLogRepository activityLogRepository,
            TaskRepository taskRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard
    ) {
        this.activityLogRepository = activityLogRepository;
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.projectAccessGuard = projectAccessGuard;
    }

    @Transactional
    public void record(
            UUID projectId,
            UUID taskId,
            UUID actorUserId,
            ActivityActorType actorType,
            String action,
            Map<String, Object> details
    ) {
        ActivityLog log = new ActivityLog();
        log.setProjectId(projectId);
        log.setTaskId(taskId);
        log.setActorUserId(actorUserId);
        log.setActorType(actorType != null ? actorType : ActivityActorType.USER);
        log.setAction(action);
        log.setDetailsJson(details != null ? details : Map.of());
        activityLogRepository.save(log);
    }

    @Transactional(readOnly = true)
    public PageResponse<ActivityLogResponse> listProjectActivities(UUID projectId, int page, int size) {
        projectAccessGuard.requireMembership(projectId);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        Page<ActivityLog> logPage = activityLogRepository.findByProjectIdOrderByCreatedAtDesc(
                projectId, PageRequest.of(safePage, safeSize)
        );
        Map<UUID, String> usernames = loadUsernames(logPage.getContent());
        return PageResponse.from(logPage, log -> toResponse(log, usernames));
    }

    @Transactional(readOnly = true)
    public List<ActivityLogResponse> listTaskActivities(UUID projectId, UUID taskId) {
        projectAccessGuard.requireMembership(projectId);
        taskRepository.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("TASK_NOT_FOUND", "Task not found"));

        List<ActivityLog> logs = activityLogRepository.findByProjectIdAndTaskIdOrderByCreatedAtDesc(projectId, taskId);
        Map<UUID, String> usernames = loadUsernames(logs);
        return logs.stream().map(log -> toResponse(log, usernames)).toList();
    }

    private Map<UUID, String> loadUsernames(List<ActivityLog> logs) {
        Set<UUID> actorIds = logs.stream()
                .map(ActivityLog::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (actorIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(actorIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
    }

    private ActivityLogResponse toResponse(ActivityLog log, Map<UUID, String> usernames) {
        String actorName = log.getActorUserId() != null
                ? usernames.getOrDefault(log.getActorUserId(), "unknown")
                : log.getActorType().name().toLowerCase();
        return new ActivityLogResponse(
                log.getId(),
                log.getProjectId(),
                log.getTaskId(),
                log.getActorUserId(),
                actorName,
                log.getActorType(),
                log.getAction(),
                log.getDetailsJson() != null ? log.getDetailsJson() : Map.of(),
                log.getCreatedAt()
        );
    }
}
