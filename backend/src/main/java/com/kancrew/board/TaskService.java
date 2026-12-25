package com.kancrew.board;

import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.dto.CreateTaskRequest;
import com.kancrew.board.dto.MoveTaskRequest;
import com.kancrew.board.dto.TaskFilterParams;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.board.dto.UpdateTaskRequest;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.notifications.webhook.WebhookDeliveryService;
import com.kancrew.notifications.webhook.WebhookEventType;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.security.AuthenticatedUser;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class TaskService {

    private static final int MIN_BLOCKED_REASON_LENGTH = 5;

    private final TaskRepository taskRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Nullable
    private final WebhookDeliveryService webhookDeliveryService;

    public TaskService(
            TaskRepository taskRepository,
            BoardColumnRepository boardColumnRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            ObjectProvider<ActivityLogService> activityLogServiceProvider
    ) {
        this(
                taskRepository,
                boardColumnRepository,
                projectRepository,
                projectMemberRepository,
                userRepository,
                projectAccessGuard,
                activityLogServiceProvider,
                null
        );
    }

    @Autowired
    public TaskService(
            TaskRepository taskRepository,
            BoardColumnRepository boardColumnRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            ObjectProvider<ActivityLogService> activityLogServiceProvider,
            @Nullable WebhookDeliveryService webhookDeliveryService
    ) {
        this.taskRepository = taskRepository;
        this.boardColumnRepository = boardColumnRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.activityLogServiceProvider = activityLogServiceProvider;
        this.webhookDeliveryService = webhookDeliveryService;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> listTasks(UUID projectId, TaskFilterParams filter) {
        projectAccessGuard.requireMembership(projectId);
        List<Task> tasks = taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId);
        if (tasks.isEmpty()) {
            return List.of();
        }

        Map<UUID, User> usersById = loadAssignees(tasks);
        Instant now = Instant.now();

        String normalizedQuery = (filter != null && filter.q() != null && !filter.q().isBlank())
                ? filter.q().trim().toLowerCase(Locale.ROOT)
                : null;
        String normalizedAssignee = (filter != null && filter.assignee() != null && !filter.assignee().isBlank())
                ? filter.assignee().trim().replaceFirst("^@+", "").toLowerCase(Locale.ROOT)
                : null;

        return tasks.stream()
                .filter(task -> matchesFilter(task, resolveAssignee(usersById, task), filter, normalizedQuery, normalizedAssignee, now))
                .map(task -> TaskResponse.from(task, resolveAssignee(usersById, task)))
                .toList();
    }

    @Transactional(readOnly = true)
    public TaskResponse getTask(UUID projectId, UUID taskId) {
        projectAccessGuard.requireMembership(projectId);
        Task task = findTaskOrThrow(projectId, taskId);
        User assignee = task.getAssigneeId() != null ? userRepository.findById(task.getAssigneeId()).orElse(null) : null;
        return TaskResponse.from(task, assignee);
    }

    @Transactional
    public TaskResponse createTask(UUID projectId, CreateTaskRequest request) {
        projectAccessGuard.requireEditor(projectId);

        BoardColumn column = boardColumnRepository.findByIdAndProjectId(request.columnId(), projectId)
                .orElseThrow(() -> new BadRequestException("INVALID_COLUMN", "Target column does not belong to this project"));

        validateAssignee(projectId, request.assigneeId());

        String title = normalizeAndValidateTitle(request.title());
        boolean blocked = Boolean.TRUE.equals(request.isBlocked());
        String blockedReason = validateBlockedState(blocked, request.blockedReason());

        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));

        String nextKey = generateNextTaskKey(projectId, project.getKeyPrefix());
        List<Task> columnTasks = taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, column.getId());
        int nextPos = columnTasks.isEmpty() ? 0 : columnTasks.get(columnTasks.size() - 1).getPosition() + 1;

        Instant now = Instant.now();
        Task task = new Task();
        task.setProjectId(projectId);
        task.setColumnId(column.getId());
        task.setStoryId(request.storyId());
        task.setAssigneeId(request.assigneeId());
        task.setTaskKey(nextKey);
        task.setTitle(title);
        task.setDescription(request.description() != null ? request.description().trim() : null);
        task.setPriority(request.priority() != null ? request.priority() : TaskPriority.MEDIUM);
        task.setDueDate(request.dueDate());
        task.setEstimateHours(request.estimateHours());
        task.setPosition(nextPos);
        task.setBlocked(blocked);
        task.setBlockedReason(blockedReason);
        task.setCreatedByAi(false);
        task.setMovedToColumnAt(now);
        task.setCompletedAt(column.isDoneColumn() ? now : null);

        Task saved = taskRepository.save(task);
        recordActivity(
                projectId,
                saved.getId(),
                saved.isCreatedByAi() ? ActivityActorType.AI : ActivityActorType.USER,
                "TASK_CREATED",
                Map.of("taskKey", saved.getTaskKey(), "title", saved.getTitle())
        );
        if (blocked) {
            dispatchBlockedWebhook(projectId, saved, blockedReason);
        }
        Map<UUID, User> users = loadAssignees(List.of(saved));
        return TaskResponse.from(saved, resolveAssignee(users, saved));
    }

    @Transactional
    public TaskResponse updateTask(UUID projectId, UUID taskId, UpdateTaskRequest request) {
        projectAccessGuard.requireEditor(projectId);
        Task task = findTaskOrThrow(projectId, taskId);

        if (request.title() != null) {
            task.setTitle(normalizeAndValidateTitle(request.title()));
        }
        if (request.description() != null) {
            task.setDescription(request.description().trim());
        }
        if (Boolean.TRUE.equals(request.clearAssignee())) {
            task.setAssigneeId(null);
        } else if (request.assigneeId() != null) {
            validateAssignee(projectId, request.assigneeId());
            task.setAssigneeId(request.assigneeId());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        if (Boolean.TRUE.equals(request.clearDueDate())) {
            task.setDueDate(null);
        } else if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }
        if (request.estimateHours() != null) {
            task.setEstimateHours(request.estimateHours());
        }

        boolean wasBlocked = task.isBlocked();
        boolean nextBlocked = request.isBlocked() != null ? request.isBlocked() : wasBlocked;
        String candidateReason = Boolean.TRUE.equals(request.clearBlockedReason())
                ? null
                : (request.blockedReason() != null ? request.blockedReason() : task.getBlockedReason());
        String validatedReason = validateBlockedState(nextBlocked, candidateReason);
        task.setBlocked(nextBlocked);
        task.setBlockedReason(validatedReason);

        Task saved = taskRepository.save(task);
        if (!wasBlocked && nextBlocked) {
            recordActivity(projectId, saved.getId(), ActivityActorType.USER, "TASK_BLOCKED",
                    Map.of("taskKey", saved.getTaskKey(), "reason", validatedReason));
            dispatchBlockedWebhook(projectId, saved, validatedReason);
        } else if (wasBlocked && !nextBlocked) {
            recordActivity(projectId, saved.getId(), ActivityActorType.USER, "TASK_UNBLOCKED",
                    Map.of("taskKey", saved.getTaskKey()));
        } else if (request.assigneeId() != null || Boolean.TRUE.equals(request.clearAssignee())) {
            recordActivity(projectId, saved.getId(), ActivityActorType.USER, "TASK_ASSIGNED",
                    Map.of("taskKey", saved.getTaskKey()));
        }
        Map<UUID, User> users = loadAssignees(List.of(saved));
        return TaskResponse.from(saved, resolveAssignee(users, saved));
    }

    private void dispatchBlockedWebhook(UUID projectId, Task saved, String reason) {
        if (webhookDeliveryService == null) {
            return;
        }
        String projectName = projectRepository.findById(projectId).map(Project::getName).orElse("Kancrew Project");
        String summary = String.format("[%s] %s bị gắn cờ BLOCKED: %s", saved.getTaskKey(), saved.getTitle(), reason);
        webhookDeliveryService.dispatchEvent(
                projectId,
                projectName,
                WebhookEventType.TASK_BLOCKED,
                summary,
                Map.of(
                        "taskId", saved.getId().toString(),
                        "taskKey", saved.getTaskKey(),
                        "title", saved.getTitle(),
                        "blockedReason", reason
                )
        );
    }

    @Transactional
    public TaskResponse moveTask(UUID projectId, UUID taskId, MoveTaskRequest request) {
        projectAccessGuard.requireEditor(projectId);
        Task task = findTaskOrThrow(projectId, taskId);

        BoardColumn targetColumn = boardColumnRepository.findByIdAndProjectId(request.targetColumnId(), projectId)
                .orElseThrow(() -> new BadRequestException("INVALID_COLUMN", "Target column does not belong to this project"));

        UUID sourceColumnId = task.getColumnId();
        boolean changedColumn = !sourceColumnId.equals(targetColumn.getId());

        if (!changedColumn) {
            List<Task> siblings = new ArrayList<>(
                    taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, sourceColumnId)
            );
            siblings.removeIf(t -> t.getId().equals(task.getId()));
            int clampedPos = clampPosition(request.targetPosition(), siblings.size());
            siblings.add(clampedPos, task);
            reindexColumn(siblings);
            taskRepository.saveAll(siblings);
        } else {
            List<Task> sourceTasks = new ArrayList<>(
                    taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, sourceColumnId)
            );
            sourceTasks.removeIf(t -> t.getId().equals(task.getId()));
            reindexColumn(sourceTasks);

            List<Task> destTasks = new ArrayList<>(
                    taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, targetColumn.getId())
            );
            destTasks.removeIf(t -> t.getId().equals(task.getId()));

            Instant now = Instant.now();
            task.setColumnId(targetColumn.getId());
            task.setMovedToColumnAt(now);
            task.setCompletedAt(targetColumn.isDoneColumn() ? now : null);

            int clampedPos = clampPosition(request.targetPosition(), destTasks.size());
            destTasks.add(clampedPos, task);
            reindexColumn(destTasks);

            if (!sourceTasks.isEmpty()) {
                taskRepository.saveAll(sourceTasks);
            }
            taskRepository.saveAll(destTasks);
            recordActivity(projectId, task.getId(), ActivityActorType.USER, "TASK_MOVED",
                    Map.of("taskKey", task.getTaskKey(), "toColumn", targetColumn.getName(), "done", targetColumn.isDoneColumn()));
        }

        Map<UUID, User> users = loadAssignees(List.of(task));
        return TaskResponse.from(task, resolveAssignee(users, task));
    }

    @Transactional
    public void deleteTask(UUID projectId, UUID taskId) {
        projectAccessGuard.requireEditor(projectId);
        Task target = findTaskOrThrow(projectId, taskId);
        UUID columnId = target.getColumnId();
        taskRepository.delete(target);

        List<Task> remaining = taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, columnId);
        if (!remaining.isEmpty()) {
            reindexColumn(remaining);
            taskRepository.saveAll(remaining);
        }
    }

    private Task findTaskOrThrow(UUID projectId, UUID taskId) {
        return taskRepository.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("TASK_NOT_FOUND", "Task not found"));
    }

    private void validateAssignee(UUID projectId, UUID assigneeId) {
        if (assigneeId != null && !projectMemberRepository.existsByProjectIdAndUserId(projectId, assigneeId)) {
            throw new BadRequestException(
                    "INVALID_ASSIGNEE",
                    "Assignee must be a member of this project",
                    List.of(new FieldErrorDetail("assigneeId", "Assignee must belong to this project", "InvalidAssignee"))
            );
        }
    }

    private String normalizeAndValidateTitle(String rawTitle) {
        String trimmed = rawTitle == null ? "" : rawTitle.trim();
        if (trimmed.isEmpty() || trimmed.length() > 255) {
            throw new BadRequestException(
                    "INVALID_TASK_TITLE",
                    "Task title must be between 1 and 255 characters",
                    List.of(new FieldErrorDetail("title", "Title must be 1-255 characters", "InvalidTitle"))
            );
        }
        return trimmed;
    }

    private String validateBlockedState(boolean blocked, String rawReason) {
        if (!blocked) {
            return null;
        }
        String trimmed = rawReason == null ? "" : rawReason.trim();
        if (trimmed.length() < MIN_BLOCKED_REASON_LENGTH) {
            throw new BadRequestException(
                    "BLOCKED_REASON_REQUIRED",
                    "Blocked reason must be at least 5 characters when task is blocked",
                    List.of(new FieldErrorDetail("blockedReason", "Blocked reason must be at least 5 characters", "MinLength"))
            );
        }
        return trimmed;
    }

    private String generateNextTaskKey(UUID projectId, String keyPrefix) {
        String prefix = (keyPrefix == null || keyPrefix.isBlank()) ? "KC" : keyPrefix.trim().toUpperCase(Locale.ROOT);
        Pattern pattern = Pattern.compile("^" + Pattern.quote(prefix) + "-(\\d+)$");
        int maxNum = 0;
        for (String existingKey : taskRepository.findTaskKeysByProjectId(projectId)) {
            if (existingKey == null) continue;
            Matcher m = pattern.matcher(existingKey);
            if (m.matches()) {
                try {
                    int n = Integer.parseInt(m.group(1));
                    if (n > maxNum) maxNum = n;
                } catch (NumberFormatException ignored) {
                    // Ignore malformed legacy keys
                }
            }
        }
        return String.format("%s-%02d", prefix, maxNum + 1);
    }

    private int clampPosition(Integer requested, int maxInclusive) {
        if (requested == null || requested > maxInclusive) {
            return maxInclusive;
        }
        return Math.max(0, requested);
    }

    private void reindexColumn(List<Task> tasks) {
        for (int i = 0; i < tasks.size(); i++) {
            tasks.get(i).setPosition(i);
        }
    }

    private void recordActivity(
            UUID projectId,
            UUID taskId,
            ActivityActorType actorType,
            String action,
            Map<String, Object> details
    ) {
        ActivityLogService service = activityLogServiceProvider != null ? activityLogServiceProvider.getIfAvailable() : null;
        if (service == null) {
            return;
        }
        UUID actorUserId = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            actorUserId = user.userId();
        }
        service.record(projectId, taskId, actorUserId, actorType, action, details);
    }

    private User resolveAssignee(Map<UUID, User> users, Task task) {
        return task.getAssigneeId() != null ? users.get(task.getAssigneeId()) : null;
    }

    private Map<UUID, User> loadAssignees(List<Task> tasks) {
        Set<UUID> assigneeIds = tasks.stream()
                .map(Task::getAssigneeId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (assigneeIds.isEmpty()) {
            return new HashMap<>();
        }
        Map<UUID, User> map = new HashMap<>();
        userRepository.findAllById(assigneeIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()))
                .forEach(map::put);
        return map;
    }

    private boolean matchesFilter(
            Task task,
            User assignee,
            TaskFilterParams filter,
            String normalizedQuery,
            String normalizedAssignee,
            Instant now
    ) {
        if (filter == null) {
            return true;
        }
        if (filter.columnId() != null && !filter.columnId().equals(task.getColumnId())) {
            return false;
        }
        if (filter.priority() != null && filter.priority() != task.getPriority()) {
            return false;
        }
        if (filter.blocked() != null && filter.blocked() != task.isBlocked()) {
            return false;
        }
        if (filter.overdue() != null) {
            boolean isOverdue = task.getCompletedAt() == null
                    && task.getDueDate() != null
                    && task.getDueDate().isBefore(now);
            if (filter.overdue() != isOverdue) {
                return false;
            }
        }
        if (normalizedAssignee != null) {
            boolean matchesId = task.getAssigneeId() != null
                    && task.getAssigneeId().toString().equalsIgnoreCase(normalizedAssignee);
            boolean matchesUsername = assignee != null
                    && assignee.getUsername() != null
                    && assignee.getUsername().equalsIgnoreCase(normalizedAssignee);
            if (!matchesId && !matchesUsername) {
                return false;
            }
        }
        if (normalizedQuery != null) {
            String key = task.getTaskKey() != null ? task.getTaskKey().toLowerCase(Locale.ROOT) : "";
            String title = task.getTitle() != null ? task.getTitle().toLowerCase(Locale.ROOT) : "";
            String desc = task.getDescription() != null ? task.getDescription().toLowerCase(Locale.ROOT) : "";
            return key.contains(normalizedQuery) || title.contains(normalizedQuery) || desc.contains(normalizedQuery);
        }
        return true;
    }
}
