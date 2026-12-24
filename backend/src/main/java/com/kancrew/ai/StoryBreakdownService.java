package com.kancrew.ai;

import com.kancrew.ai.dto.CreateUserStoryRequest;
import com.kancrew.ai.dto.StoryBreakdownConfirmRequest;
import com.kancrew.ai.dto.StoryBreakdownConfirmRequest.ConfirmTaskItem;
import com.kancrew.ai.dto.StoryBreakdownDraftResponse;
import com.kancrew.ai.dto.StoryBreakdownPreviewRequest;
import com.kancrew.ai.dto.StoryBreakdownPreviewResponse;
import com.kancrew.ai.dto.UserStoryResponse;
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
import com.kancrew.config.AiProperties;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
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
public class StoryBreakdownService {

    static final LlmJsonSchema BREAKDOWN_SCHEMA = new LlmJsonSchema(LlmJsonSchema.object(
            Map.of("tasks", LlmJsonSchema.array(
                    LlmJsonSchema.object(
                            Map.of(
                                    "title", LlmJsonSchema.string(3, 200),
                                    "description", LlmJsonSchema.string(0, 1500),
                                    "priority", LlmJsonSchema.enumString(List.of("LOW", "MEDIUM", "HIGH", "URGENT")),
                                    "estimateHours", LlmJsonSchema.number(0.5, 80.0),
                                    "suggestedUsername", LlmJsonSchema.string(0, 60)
                            ),
                            List.of("title", "priority", "estimateHours")
                    ),
                    1,
                    10
            )),
            List.of("tasks")
    ));

    public record LlmTaskItem(
            String title,
            String description,
            String priority,
            Double estimateHours,
            String suggestedUsername
    ) {
    }

    public record LlmBreakdownEnvelope(List<LlmTaskItem> tasks) {
    }

    private final UserStoryRepository userStoryRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final TaskRepository taskRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final LlmClientService llmClientService;
    private final AiProperties aiProperties;
    private final ObjectProvider<ActivityLogService> activityLogServiceProvider;

    public StoryBreakdownService(
            UserStoryRepository userStoryRepository,
            BoardColumnRepository boardColumnRepository,
            TaskRepository taskRepository,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            ProjectAccessGuard projectAccessGuard,
            LlmClientService llmClientService,
            AiProperties aiProperties,
            ObjectProvider<ActivityLogService> activityLogServiceProvider
    ) {
        this.userStoryRepository = userStoryRepository;
        this.boardColumnRepository = boardColumnRepository;
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.llmClientService = llmClientService;
        this.aiProperties = aiProperties;
        this.activityLogServiceProvider = activityLogServiceProvider;
    }

    @Transactional(readOnly = true)
    public List<UserStoryResponse> listStories(UUID projectId) {
        projectAccessGuard.requireMembership(projectId);
        return userStoryRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(UserStoryResponse::from)
                .toList();
    }

    @Transactional
    public UserStoryResponse createStory(UUID projectId, CreateUserStoryRequest request) {
        ProjectMember actor = projectAccessGuard.requireEditor(projectId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ForbiddenException("PROJECT_ARCHIVED", "Cannot create user stories in an archived project");
        }

        UserStory story = new UserStory();
        story.setProjectId(projectId);
        story.setTitle(request.title().trim());
        story.setDescription(trimOrNull(request.description()));
        story.setAcceptanceCriteria(trimOrNull(request.acceptanceCriteria()));
        story.setPriority(request.priority() != null ? request.priority() : TaskPriority.MEDIUM);
        story.setCreatedBy(actor.getUserId());

        return UserStoryResponse.from(userStoryRepository.save(story));
    }

    public StoryBreakdownPreviewResponse previewBreakdown(UUID projectId, StoryBreakdownPreviewRequest request) {
        ProjectMember actor = projectAccessGuard.requireEditor(projectId);

        String storyTitle;
        String storyDesc = "";
        String acceptanceCriteria = "";
        UUID resolvedStoryId = null;

        if (request != null && request.storyId() != null) {
            UserStory story = userStoryRepository.findByIdAndProjectId(request.storyId(), projectId)
                    .orElseThrow(() -> new BadRequestException(
                            "INVALID_STORY",
                            "User story does not belong to this project",
                            List.of(new FieldErrorDetail("storyId", "Story not found in this project", "InvalidStory"))
                    ));
            resolvedStoryId = story.getId();
            storyTitle = story.getTitle();
            storyDesc = story.getDescription() != null ? story.getDescription() : "";
            acceptanceCriteria = story.getAcceptanceCriteria() != null ? story.getAcceptanceCriteria() : "";
        } else {
            String customTitle = request != null ? trimOrNull(request.customTitle()) : null;
            String customContext = request != null ? trimOrNull(request.customContext()) : null;
            String customDesc = request != null ? trimOrNull(request.customDescription()) : null;
            if (customTitle == null && customContext == null && customDesc == null) {
                throw new BadRequestException(
                        "INVALID_STORY_INPUT",
                        "Provide either a valid storyId or custom story details",
                        List.of(new FieldErrorDetail("customTitle", "Story selection or custom description is required", "Required"))
                );
            }
            storyTitle = customTitle != null ? customTitle : (customContext != null ? customContext : customDesc);
            storyDesc = customDesc != null ? customDesc : "";
        }

        List<BoardColumn> columns = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        UUID defaultColumnId = columns.stream()
                .filter(c -> !c.isDoneColumn())
                .findFirst()
                .or(() -> columns.stream().findFirst())
                .map(BoardColumn::getId)
                .orElse(null);

        Map<String, User> membersByLower = loadProjectMemberUsers(projectId);
        String availableMembers = membersByLower.values().stream()
                .map(u -> "@" + u.getUsername())
                .sorted()
                .collect(Collectors.joining(", "));
        String availableColumns = columns.stream()
                .map(BoardColumn::getName)
                .collect(Collectors.joining(" -> "));

        Map<String, String> untrustedInputs = new LinkedHashMap<>();
        untrustedInputs.put("storyTitle", storyTitle);
        if (!storyDesc.isBlank()) {
            untrustedInputs.put("storyDescription", storyDesc);
        }
        if (!acceptanceCriteria.isBlank()) {
            untrustedInputs.put("acceptanceCriteria", acceptanceCriteria);
        }
        String extraContext = request != null ? trimOrNull(request.customContext()) : null;
        if (extraContext != null) {
            untrustedInputs.put("additionalContext", extraContext);
        }

        String systemInstruction = """
                You are an expert Agile Kanban tech lead breaking a User Story into 3 to 6 actionable engineering tasks.
                Columns in this project: [%s].
                Project members available for suggestedUsername (without @): [%s].
                Only suggest usernames from the listed project members, or leave suggestedUsername empty.
                Return concise Vietnamese task titles and descriptions matching the JSON Schema.
                """.formatted(availableColumns, availableMembers.isBlank() ? "none" : availableMembers);

        LlmExecutionResult<LlmBreakdownEnvelope> llmResult = llmClientService.execute(new LlmExecutionRequest<>(
                projectId,
                actor.getUserId(),
                actor.getRole(),
                AiFeature.STORY_BREAKDOWN,
                systemInstruction,
                "Break down the following untrusted user story specification into concrete Kanban tasks:",
                untrustedInputs,
                BREAKDOWN_SCHEMA,
                LlmBreakdownEnvelope.class,
                () -> new LlmBreakdownEnvelope(List.of()),
                false
        ));

        String effectiveModel = aiProperties.getModel() != null && !aiProperties.getModel().isBlank()
                ? aiProperties.getModel()
                : "gemini-2.5-flash";

        if (llmResult.usedFallback()) {
            return new StoryBreakdownPreviewResponse(
                    projectId,
                    resolvedStoryId,
                    storyTitle,
                    effectiveModel,
                    true,
                    llmResult.retried(),
                    buildFriendlyFallbackMessage(llmResult.errorCode()),
                    true,
                    List.of()
            );
        }

        List<LlmTaskItem> items = llmResult.data() != null && llmResult.data().tasks() != null
                ? llmResult.data().tasks()
                : List.of();

        List<StoryBreakdownDraftResponse> drafts = new ArrayList<>(items.size());
        for (int i = 0; i < items.size(); i++) {
            LlmTaskItem item = items.get(i);
            String title = item.title() != null ? item.title().trim() : "";
            if (title.isEmpty()) {
                continue;
            }
            if (title.length() > 255) {
                title = title.substring(0, 255);
            }
            String desc = item.description() != null ? item.description().trim() : "";
            TaskPriority priority = parsePriority(item.priority());
            BigDecimal est = clampEstimateHours(item.estimateHours());

            String rawUsername = item.suggestedUsername() != null
                    ? item.suggestedUsername().trim().replaceFirst("^@+", "").toLowerCase(Locale.ROOT)
                    : "";
            User suggestedUser = membersByLower.get(rawUsername);

            drafts.add(new StoryBreakdownDraftResponse(
                    "ai-" + (i + 1),
                    title,
                    desc,
                    priority,
                    est,
                    defaultColumnId,
                    suggestedUser != null ? suggestedUser.getId() : null,
                    suggestedUser != null ? suggestedUser.getUsername() : null
            ));
        }

        return new StoryBreakdownPreviewResponse(
                projectId,
                resolvedStoryId,
                storyTitle,
                effectiveModel,
                false,
                llmResult.retried(),
                null,
                true,
                drafts
        );
    }

    @Transactional
    public List<TaskResponse> confirmBreakdown(UUID projectId, StoryBreakdownConfirmRequest request) {
        ProjectMember actor = projectAccessGuard.requireEditor(projectId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));

        if (project.getStatus() == ProjectStatus.ARCHIVED) {
            throw new ForbiddenException("PROJECT_ARCHIVED", "Cannot add tasks to an archived project");
        }

        UUID storyId = request.storyId();
        if (storyId != null && userStoryRepository.findByIdAndProjectId(storyId, projectId).isEmpty()) {
            throw new BadRequestException(
                    "INVALID_STORY",
                    "User story does not belong to this project",
                    List.of(new FieldErrorDetail("storyId", "Story does not belong to this project", "InvalidStory"))
            );
        }

        Map<UUID, BoardColumn> columnsById = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId).stream()
                .collect(Collectors.toMap(BoardColumn::getId, Function.identity()));

        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        Set<UUID> memberUserIds = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        Map<UUID, User> usersById = userRepository.findAllById(memberUserIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        Map<UUID, Integer> nextPositionByColumn = computeNextTaskPositions(projectId);
        int nextKeyNum = findMaxTaskKeyNumber(projectId, project.getKeyPrefix()) + 1;
        String keyPrefix = normalizeKeyPrefix(project.getKeyPrefix());

        Instant now = Instant.now();
        List<Task> tasksToSave = new ArrayList<>(request.tasks().size());

        for (int i = 0; i < request.tasks().size(); i++) {
            ConfirmTaskItem item = request.tasks().get(i);
            BoardColumn targetColumn = columnsById.get(item.columnId());
            if (targetColumn == null) {
                throw new BadRequestException(
                        "INVALID_COLUMN",
                        "Target column does not belong to this project",
                        List.of(new FieldErrorDetail("tasks[" + i + "].columnId", "Column does not belong to this project", "InvalidColumn"))
                );
            }

            if (item.assigneeId() != null && !memberUserIds.contains(item.assigneeId())) {
                throw new BadRequestException(
                        "INVALID_ASSIGNEE",
                        "Assignee must be a member of this project",
                        List.of(new FieldErrorDetail("tasks[" + i + "].assigneeId", "Assignee does not belong to this project", "InvalidAssignee"))
                );
            }

            String cleanTitle = item.title().trim();
            if (cleanTitle.isEmpty() || cleanTitle.length() > 255) {
                throw new BadRequestException(
                        "INVALID_TASK_TITLE",
                        "Task title must be between 1 and 255 characters",
                        List.of(new FieldErrorDetail("tasks[" + i + "].title", "Title must be 1-255 characters", "InvalidTitle"))
                );
            }

            BigDecimal est = item.estimateHours();
            if (est != null && (est.compareTo(BigDecimal.ZERO) < 0 || est.compareTo(new BigDecimal("999.99")) > 0)) {
                throw new BadRequestException(
                        "INVALID_ESTIMATE_HOURS",
                        "Estimate hours must be between 0 and 999.99",
                        List.of(new FieldErrorDetail("tasks[" + i + "].estimateHours", "Estimate hours must be between 0 and 999.99", "Range"))
                );
            }

            int pos = nextPositionByColumn.getOrDefault(targetColumn.getId(), 0);
            nextPositionByColumn.put(targetColumn.getId(), pos + 1);

            Task task = new Task();
            task.setProjectId(projectId);
            task.setColumnId(targetColumn.getId());
            task.setStoryId(storyId);
            task.setAssigneeId(item.assigneeId());
            task.setTaskKey(String.format("%s-%02d", keyPrefix, nextKeyNum++));
            task.setTitle(cleanTitle);
            task.setDescription(trimOrNull(item.description()));
            task.setPriority(item.priority() != null ? item.priority() : TaskPriority.MEDIUM);
            task.setEstimateHours(est);
            task.setPosition(pos);
            task.setBlocked(false);
            task.setCreatedByAi(true);
            task.setMovedToColumnAt(now);
            task.setCompletedAt(targetColumn.isDoneColumn() ? now : null);
            tasksToSave.add(task);
        }

        List<Task> savedTasks = taskRepository.saveAll(tasksToSave);
        recordAiActivity(projectId, actor.getUserId(), savedTasks);

        return savedTasks.stream()
                .map(t -> TaskResponse.from(t, t.getAssigneeId() != null ? usersById.get(t.getAssigneeId()) : null))
                .toList();
    }

    private Map<String, User> loadProjectMemberUsers(UUID projectId) {
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        if (members.isEmpty()) {
            return Map.of();
        }
        Set<UUID> ids = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        Map<String, User> byUsernameLower = new HashMap<>();
        for (User u : userRepository.findAllById(ids)) {
            if (u.getUsername() != null) {
                byUsernameLower.put(u.getUsername().toLowerCase(Locale.ROOT), u);
            }
        }
        return byUsernameLower;
    }

    private Map<UUID, Integer> computeNextTaskPositions(UUID projectId) {
        Map<UUID, Integer> nextPos = new HashMap<>();
        for (Task t : taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId)) {
            nextPos.merge(t.getColumnId(), t.getPosition() + 1, Math::max);
        }
        return nextPos;
    }

    private int findMaxTaskKeyNumber(UUID projectId, String keyPrefix) {
        String prefix = normalizeKeyPrefix(keyPrefix);
        Pattern pattern = Pattern.compile("^" + Pattern.quote(prefix) + "-(\\d+)$");
        int maxNum = 0;
        for (String key : taskRepository.findTaskKeysByProjectId(projectId)) {
            if (key == null) continue;
            Matcher m = pattern.matcher(key);
            if (m.matches()) {
                try {
                    maxNum = Math.max(maxNum, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ignored) {
                    // Ignore malformed legacy keys
                }
            }
        }
        return maxNum;
    }

    private String normalizeKeyPrefix(String rawPrefix) {
        return (rawPrefix == null || rawPrefix.isBlank()) ? "KC" : rawPrefix.trim().toUpperCase(Locale.ROOT);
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

    private static BigDecimal clampEstimateHours(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return BigDecimal.valueOf(2.0);
        }
        double clamped = Math.max(0.5, Math.min(80.0, value));
        return BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_UP);
    }

    private static String buildFriendlyFallbackMessage(String errorCode) {
        if ("API_KEY_MISSING".equals(errorCode)) {
            return "Hệ thống chưa cấu hình AI API key. Bạn vẫn có thể thêm task thủ công ở bảng bên dưới.";
        }
        if ("LLM_TIMEOUT".equals(errorCode)) {
            return "AI phản hồi quá thời gian (25s). Vui lòng thử lại sau hoặc thêm task thủ công bên dưới.";
        }
        return "AI tạm thời không thể tạo đề xuất hợp lệ sau khi thử lại. Bạn có thể tự thêm task thủ công bên dưới.";
    }

    private static String trimOrNull(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }

    private void recordAiActivity(UUID projectId, UUID actorUserId, List<Task> savedTasks) {
        ActivityLogService service = activityLogServiceProvider.getIfAvailable();
        if (service != null) {
            List<String> keys = savedTasks.stream().map(Task::getTaskKey).toList();
            service.record(
                    projectId,
                    savedTasks.isEmpty() ? null : savedTasks.get(0).getId(),
                    actorUserId,
                    ActivityActorType.AI,
                    "AI_TASKS_CREATED",
                    Map.of("taskCount", savedTasks.size(), "taskKeys", keys)
            );
        }
    }
}
