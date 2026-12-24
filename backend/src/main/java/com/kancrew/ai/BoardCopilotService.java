package com.kancrew.ai;

import com.kancrew.ai.dto.CopilotActionProposalResponse;
import com.kancrew.ai.dto.CopilotConfirmRequest;
import com.kancrew.ai.dto.CopilotConfirmResponse;
import com.kancrew.ai.dto.CopilotProposeRequest;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.ActivityActorType;
import com.kancrew.board.ActivityLogService;
import com.kancrew.board.BoardColumn;
import com.kancrew.board.BoardColumnRepository;
import com.kancrew.board.Task;
import com.kancrew.board.TaskPriority;
import com.kancrew.board.TaskRepository;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class BoardCopilotService {

    private static final int MIN_BLOCKED_REASON_LEN = 5;
    private static final int MAX_CONTEXT_TASKS = 40;

    static final LlmJsonSchema COPILOT_SCHEMA = new LlmJsonSchema(LlmJsonSchema.object(
            Map.of(
                    "actionType", LlmJsonSchema.enumString(List.of(
                            "CREATE_TASK", "MOVE_TASK", "ASSIGN_TASK", "FLAG_BLOCKED", "QUERY_SUMMARY"
                    )),
                    "summary", LlmJsonSchema.string(3, 800),
                    "taskKey", LlmJsonSchema.string(0, 30),
                    "title", LlmJsonSchema.string(0, 255),
                    "description", LlmJsonSchema.string(0, 1500),
                    "priority", LlmJsonSchema.enumString(List.of("LOW", "MEDIUM", "HIGH", "URGENT")),
                    "targetColumnName", LlmJsonSchema.string(0, 80),
                    "assigneeUsername", LlmJsonSchema.string(0, 60),
                    "blockedReason", LlmJsonSchema.string(0, 500)
            ),
            List.of("actionType", "summary")
    ));

    public record LlmCopilotOutput(
            String actionType,
            String summary,
            String taskKey,
            String title,
            String description,
            String priority,
            String targetColumnName,
            String assigneeUsername,
            String blockedReason
    ) {
    }

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final TaskRepository taskRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final LlmClientService llmClientService;
    private final ObjectProvider<ActivityLogService> activityLogServiceProvider;

    public BoardCopilotService(
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            BoardColumnRepository boardColumnRepository,
            TaskRepository taskRepository,
            ProjectAccessGuard projectAccessGuard,
            LlmClientService llmClientService,
            ObjectProvider<ActivityLogService> activityLogServiceProvider
    ) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.boardColumnRepository = boardColumnRepository;
        this.taskRepository = taskRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.llmClientService = llmClientService;
        this.activityLogServiceProvider = activityLogServiceProvider;
    }

    public CopilotActionProposalResponse propose(UUID projectId, CopilotProposeRequest request) {
        ProjectMember actor = projectAccessGuard.requireMembership(projectId);
        List<BoardColumn> columns = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        Map<String, User> membersByLower = loadProjectMembersByUsernameLower(projectId);
        List<Task> tasks = taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId);

        Map<UUID, BoardColumn> columnsById = columns.stream()
                .collect(Collectors.toMap(BoardColumn::getId, Function.identity()));
        Map<String, BoardColumn> columnsByLowerName = columns.stream()
                .collect(Collectors.toMap(c -> c.getName().toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> a));
        Map<String, Task> tasksByKeyLower = tasks.stream()
                .collect(Collectors.toMap(t -> t.getTaskKey().toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> a));
        Map<UUID, User> usersById = membersByLower.values().stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a));

        String compactContext = buildMinimalProjectContext(columns, membersByLower, tasks, columnsById, usersById);
        String systemInstruction = """
                You are Kancrew Board Copilot. Interpret a natural language command strictly within the bound project.
                Allowed actionType values ONLY: CREATE_TASK, MOVE_TASK, ASSIGN_TASK, FLAG_BLOCKED, QUERY_SUMMARY.
                NEVER propose deleting projects, changing member roles, modifying system settings, or accessing other projects.
                If the user asks for forbidden actions or the command is unclear, return actionType="QUERY_SUMMARY" and politely explain in Vietnamese.
                For CREATE_TASK provide title, priority, targetColumnName (must match listed columns), and optional assigneeUsername.
                For MOVE_TASK provide taskKey and targetColumnName.
                For ASSIGN_TASK provide taskKey and assigneeUsername (from listed members).
                For FLAG_BLOCKED provide taskKey and blockedReason (at least 5 characters).
                Respond in concise Vietnamese matching the JSON Schema.
                """;

        Map<String, String> untrustedInputs = new LinkedHashMap<>();
        untrustedInputs.put("boardContext", compactContext);
        untrustedInputs.put("userCommand", request.message().trim());

        LlmExecutionResult<LlmCopilotOutput> llmResult = llmClientService.execute(new LlmExecutionRequest<>(
                projectId,
                actor.getUserId(),
                actor.getRole(),
                AiFeature.BOARD_COPILOT,
                systemInstruction,
                "Analyze this user command and propose exactly one safe action (do not mutate anything directly):",
                untrustedInputs,
                COPILOT_SCHEMA,
                LlmCopilotOutput.class,
                () -> new LlmCopilotOutput(
                        "QUERY_SUMMARY",
                        "AI Copilot tạm thời không hiểu lệnh hoặc đang gặp sự cố. Bảng Kanban được giữ nguyên an toàn.",
                        null, null, null, null, null, null, null
                ),
                false
        ));

        LlmCopilotOutput output = llmResult.data();
        CopilotActionType actionType = parseActionType(output != null ? output.actionType() : null);
        boolean isWriteAction = actionType != CopilotActionType.QUERY_SUMMARY;
        boolean canUserExecute = !isWriteAction || actor.getRole().isAtLeast(ProjectRole.MEMBER);

        Task matchedTask = null;
        if (output != null && output.taskKey() != null && !output.taskKey().isBlank()) {
            matchedTask = tasksByKeyLower.get(output.taskKey().trim().toLowerCase(Locale.ROOT));
        }

        BoardColumn matchedCol = null;
        if (output != null && output.targetColumnName() != null && !output.targetColumnName().isBlank()) {
            matchedCol = columnsByLowerName.get(output.targetColumnName().trim().toLowerCase(Locale.ROOT));
        }
        if (matchedCol == null && actionType == CopilotActionType.CREATE_TASK && !columns.isEmpty()) {
            matchedCol = columns.stream().filter(c -> !c.isDoneColumn()).findFirst().orElse(columns.get(0));
        }

        User matchedAssignee = null;
        if (output != null && output.assigneeUsername() != null && !output.assigneeUsername().isBlank()) {
            String normalized = output.assigneeUsername().trim().replaceFirst("^@+", "").toLowerCase(Locale.ROOT);
            matchedAssignee = membersByLower.get(normalized);
        }

        String summary = (output != null && output.summary() != null && !output.summary().isBlank())
                ? output.summary().trim()
                : "Đề xuất thao tác từ AI Copilot.";
        if (isWriteAction && !canUserExecute) {
            summary = summary + " (Quyền VIEWER chỉ xem, không thể xác nhận thao tác ghi.)";
        }

        return new CopilotActionProposalResponse(
                projectId,
                actionType,
                summary,
                isWriteAction && !llmResult.usedFallback(),
                canUserExecute,
                llmResult.usedFallback(),
                llmResult.usedFallback() ? "AI tạm thời không thể phân tích lệnh sau khi thử lại." : null,
                matchedTask != null ? matchedTask.getId() : null,
                matchedTask != null ? matchedTask.getTaskKey() : (output != null ? trimOrNull(output.taskKey()) : null),
                output != null ? trimOrNull(output.title()) : null,
                output != null ? trimOrNull(output.description()) : null,
                parsePriority(output != null ? output.priority() : null),
                matchedCol != null ? matchedCol.getId() : null,
                matchedCol != null ? matchedCol.getName() : null,
                matchedAssignee != null ? matchedAssignee.getId() : null,
                matchedAssignee != null ? matchedAssignee.getUsername() : null,
                output != null ? trimOrNull(output.blockedReason()) : null
        );
    }

    @Transactional
    public CopilotConfirmResponse confirm(UUID projectId, CopilotConfirmRequest request) {
        ProjectMember actor = projectAccessGuard.requireEditor(projectId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ForbiddenException("PROJECT_ARCHIVED", "Cannot modify tasks in an archived project");
        }

        CopilotActionType actionType = request.actionType();
        if (actionType == CopilotActionType.QUERY_SUMMARY) {
            throw new BadRequestException("READ_ONLY_ACTION", "QUERY_SUMMARY does not modify board data");
        }

        return switch (actionType) {
            case CREATE_TASK -> executeCreateTask(project, actor.getUserId(), request);
            case MOVE_TASK -> executeMoveTask(projectId, actor.getUserId(), request);
            case ASSIGN_TASK -> executeAssignTask(projectId, actor.getUserId(), request);
            case FLAG_BLOCKED -> executeFlagBlocked(projectId, actor.getUserId(), request);
            case QUERY_SUMMARY -> throw new BadRequestException("READ_ONLY_ACTION", "Read-only action");
        };
    }

    private CopilotConfirmResponse executeCreateTask(Project project, UUID actorUserId, CopilotConfirmRequest request) {
        UUID projectId = project.getId();
        String title = trimOrNull(request.title());
        if (title == null || title.length() > 255) {
            throw new BadRequestException(
                    "INVALID_TASK_TITLE",
                    "Task title must be between 1 and 255 characters",
                    List.of(new FieldErrorDetail("title", "Title must be 1-255 characters", "InvalidTitle"))
            );
        }
        BoardColumn column = requireProjectColumn(projectId, request.targetColumnId());
        User assignee = validateAndLoadOptionalAssignee(projectId, request.assigneeId());

        List<Task> existingColTasks = taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, column.getId());
        int nextPos = existingColTasks.isEmpty() ? 0 : existingColTasks.get(existingColTasks.size() - 1).getPosition() + 1;
        String nextKey = generateNextTaskKey(projectId, project.getKeyPrefix());

        Instant now = Instant.now();
        Task task = new Task();
        task.setProjectId(projectId);
        task.setColumnId(column.getId());
        task.setAssigneeId(assignee != null ? assignee.getId() : null);
        task.setTaskKey(nextKey);
        task.setTitle(title);
        task.setDescription(trimOrNull(request.description()));
        task.setPriority(request.priority() != null ? request.priority() : TaskPriority.MEDIUM);
        task.setPosition(nextPos);
        task.setBlocked(false);
        task.setCreatedByAi(true);
        task.setMovedToColumnAt(now);
        task.setCompletedAt(column.isDoneColumn() ? now : null);

        Task saved = taskRepository.save(task);
        recordCopilotActivity(projectId, saved.getId(), actorUserId, "COPILOT_CREATE_TASK",
                Map.of("taskKey", saved.getTaskKey(), "title", saved.getTitle(), "column", column.getName()));

        return new CopilotConfirmResponse(
                projectId,
                CopilotActionType.CREATE_TASK,
                "Đã tạo task " + saved.getTaskKey() + " ở cột " + column.getName(),
                TaskResponse.from(saved, assignee)
        );
    }

    private CopilotConfirmResponse executeMoveTask(UUID projectId, UUID actorUserId, CopilotConfirmRequest request) {
        Task task = requireProjectTask(projectId, request.taskId());
        BoardColumn targetCol = requireProjectColumn(projectId, request.targetColumnId());

        List<Task> destTasks = taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, targetCol.getId());
        int nextPos = destTasks.isEmpty() ? 0 : destTasks.get(destTasks.size() - 1).getPosition() + 1;

        Instant now = Instant.now();
        task.setColumnId(targetCol.getId());
        task.setPosition(nextPos);
        task.setMovedToColumnAt(now);
        task.setCompletedAt(targetCol.isDoneColumn() ? now : null);

        Task saved = taskRepository.save(task);
        User assignee = saved.getAssigneeId() != null ? userRepository.findById(saved.getAssigneeId()).orElse(null) : null;
        recordCopilotActivity(projectId, saved.getId(), actorUserId, "COPILOT_MOVE_TASK",
                Map.of("taskKey", saved.getTaskKey(), "toColumn", targetCol.getName()));

        return new CopilotConfirmResponse(
                projectId,
                CopilotActionType.MOVE_TASK,
                "Đã chuyển " + saved.getTaskKey() + " sang cột " + targetCol.getName(),
                TaskResponse.from(saved, assignee)
        );
    }

    private CopilotConfirmResponse executeAssignTask(UUID projectId, UUID actorUserId, CopilotConfirmRequest request) {
        Task task = requireProjectTask(projectId, request.taskId());
        User assignee = validateAndLoadOptionalAssignee(projectId, request.assigneeId());

        task.setAssigneeId(assignee != null ? assignee.getId() : null);
        Task saved = taskRepository.save(task);
        recordCopilotActivity(projectId, saved.getId(), actorUserId, "COPILOT_ASSIGN_TASK",
                Map.of("taskKey", saved.getTaskKey(), "assignee", assignee != null ? assignee.getUsername() : "unassigned"));

        String msg = assignee != null
                ? "Đã giao " + saved.getTaskKey() + " cho @" + assignee.getUsername()
                : "Đã bỏ gán người thực hiện cho " + saved.getTaskKey();
        return new CopilotConfirmResponse(projectId, CopilotActionType.ASSIGN_TASK, msg, TaskResponse.from(saved, assignee));
    }

    private CopilotConfirmResponse executeFlagBlocked(UUID projectId, UUID actorUserId, CopilotConfirmRequest request) {
        Task task = requireProjectTask(projectId, request.taskId());
        String reason = trimOrNull(request.blockedReason());
        if (reason == null || reason.length() < MIN_BLOCKED_REASON_LEN) {
            throw new BadRequestException(
                    "BLOCKED_REASON_REQUIRED",
                    "Blocked reason must be at least 5 characters",
                    List.of(new FieldErrorDetail("blockedReason", "Blocked reason must be at least 5 characters", "MinLength"))
            );
        }

        task.setBlocked(true);
        task.setBlockedReason(reason);
        Task saved = taskRepository.save(task);
        User assignee = saved.getAssigneeId() != null ? userRepository.findById(saved.getAssigneeId()).orElse(null) : null;
        recordCopilotActivity(projectId, saved.getId(), actorUserId, "COPILOT_FLAG_BLOCKED",
                Map.of("taskKey", saved.getTaskKey(), "reason", reason));

        return new CopilotConfirmResponse(
                projectId,
                CopilotActionType.FLAG_BLOCKED,
                "Đã gắn cờ Blocked cho " + saved.getTaskKey(),
                TaskResponse.from(saved, assignee)
        );
    }

    private Task requireProjectTask(UUID projectId, UUID taskId) {
        if (taskId == null) {
            throw new BadRequestException("TASK_ID_REQUIRED", "taskId is required for this action");
        }
        return taskRepository.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("TASK_NOT_FOUND", "Task not found in this project"));
    }

    private BoardColumn requireProjectColumn(UUID projectId, UUID columnId) {
        if (columnId == null) {
            throw new BadRequestException("INVALID_COLUMN", "Target columnId is required");
        }
        return boardColumnRepository.findByIdAndProjectId(columnId, projectId)
                .orElseThrow(() -> new BadRequestException("INVALID_COLUMN", "Target column does not belong to this project"));
    }

    private User validateAndLoadOptionalAssignee(UUID projectId, UUID assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        if (!projectMemberRepository.existsByProjectIdAndUserId(projectId, assigneeId)) {
            throw new BadRequestException(
                    "INVALID_ASSIGNEE",
                    "Assignee must be a member of this project",
                    List.of(new FieldErrorDetail("assigneeId", "Assignee does not belong to this project", "InvalidAssignee"))
            );
        }
        return userRepository.findById(assigneeId).orElse(null);
    }

    private Map<String, User> loadProjectMembersByUsernameLower(UUID projectId) {
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        if (members.isEmpty()) {
            return Map.of();
        }
        Set<UUID> ids = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        Map<String, User> map = new HashMap<>();
        for (User u : userRepository.findAllById(ids)) {
            if (u.getUsername() != null) {
                map.put(u.getUsername().toLowerCase(Locale.ROOT), u);
            }
        }
        return map;
    }

    private String buildMinimalProjectContext(
            List<BoardColumn> columns,
            Map<String, User> membersByLower,
            List<Task> tasks,
            Map<UUID, BoardColumn> columnsById,
            Map<UUID, User> usersById
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("Columns: ")
                .append(columns.stream().map(BoardColumn::getName).collect(Collectors.joining(", ")))
                .append('\n');
        sb.append("Members: ")
                .append(membersByLower.values().stream().map(u -> "@" + u.getUsername()).sorted().collect(Collectors.joining(", ")))
                .append('\n');
        sb.append("Tasks (max ").append(MAX_CONTEXT_TASKS).append("):\n");
        tasks.stream().limit(MAX_CONTEXT_TASKS).forEach(t -> {
            BoardColumn col = columnsById.get(t.getColumnId());
            User u = t.getAssigneeId() != null ? usersById.get(t.getAssigneeId()) : null;
            sb.append("- ").append(t.getTaskKey())
                    .append(" [").append(col != null ? col.getName() : "?").append("] ")
                    .append(t.getTitle())
                    .append(" (").append(t.getPriority());
            if (u != null) sb.append(", @").append(u.getUsername());
            if (t.isBlocked()) sb.append(", BLOCKED");
            sb.append(")\n");
        });
        return sb.toString();
    }

    private String generateNextTaskKey(UUID projectId, String keyPrefix) {
        String prefix = (keyPrefix == null || keyPrefix.isBlank()) ? "KC" : keyPrefix.trim().toUpperCase(Locale.ROOT);
        Pattern pattern = Pattern.compile("^" + Pattern.quote(prefix) + "-(\\d+)$");
        int maxNum = 0;
        for (String existing : taskRepository.findTaskKeysByProjectId(projectId)) {
            if (existing == null) continue;
            Matcher m = pattern.matcher(existing);
            if (m.matches()) {
                try {
                    maxNum = Math.max(maxNum, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ignored) {
                    // Ignore malformed legacy keys
                }
            }
        }
        return String.format("%s-%02d", prefix, maxNum + 1);
    }

    private static CopilotActionType parseActionType(String raw) {
        if (raw == null || raw.isBlank()) {
            return CopilotActionType.QUERY_SUMMARY;
        }
        try {
            return CopilotActionType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return CopilotActionType.QUERY_SUMMARY;
        }
    }

    private static TaskPriority parsePriority(String raw) {
        if (raw == null || raw.isBlank()) {
            return TaskPriority.MEDIUM;
        }
        try {
            return TaskPriority.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return TaskPriority.MEDIUM;
        }
    }

    private static String trimOrNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }

    private void recordCopilotActivity(
            UUID projectId,
            UUID taskId,
            UUID actorUserId,
            String action,
            Map<String, Object> details
    ) {
        ActivityLogService service = activityLogServiceProvider.getIfAvailable();
        if (service != null) {
            service.record(projectId, taskId, actorUserId, ActivityActorType.AI, action, details);
        }
    }
}
