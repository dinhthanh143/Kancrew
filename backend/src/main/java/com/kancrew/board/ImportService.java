package com.kancrew.board;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.FormulaInjectionSanitizer.SanitizedValue;
import com.kancrew.board.ImportFileValidator.ValidatedFile;
import com.kancrew.board.ImportSpreadsheetParser.ParsedSpreadsheet;
import com.kancrew.board.TrelloImportParser.ParsedTrelloBoard;
import com.kancrew.board.dto.ColumnResponse;
import com.kancrew.board.dto.ImportColumnMapping;
import com.kancrew.board.dto.ImportCommitRequest;
import com.kancrew.board.dto.ImportCommitRequest.CommitColumnItem;
import com.kancrew.board.dto.ImportCommitRequest.CommitTaskItem;
import com.kancrew.board.dto.ImportCommitResponse;
import com.kancrew.board.dto.ImportPreviewResponse;
import com.kancrew.board.dto.ImportPreviewRow;
import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.board.dto.ImportSubtaskItem;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class ImportService {

    private static final int MAX_COLUMN_NAME_LEN = 80;
    private static final int MAX_TASK_TITLE_LEN = 255;

    private final ImportFileValidator fileValidator;
    private final TrelloImportParser trelloParser;
    private final ImportSpreadsheetParser spreadsheetParser;
    private final FormulaInjectionSanitizer sanitizer;
    private final ObjectMapper objectMapper;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final BoardColumnRepository boardColumnRepository;
    private final TaskRepository taskRepository;
    private final SubtaskRepository subtaskRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final ObjectProvider<ActivityLogService> activityLogServiceProvider;

    public ImportService(
            ImportFileValidator fileValidator,
            TrelloImportParser trelloParser,
            ImportSpreadsheetParser spreadsheetParser,
            FormulaInjectionSanitizer sanitizer,
            ObjectMapper objectMapper,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            BoardColumnRepository boardColumnRepository,
            TaskRepository taskRepository,
            SubtaskRepository subtaskRepository,
            ProjectAccessGuard projectAccessGuard,
            ObjectProvider<ActivityLogService> activityLogServiceProvider
    ) {
        this.fileValidator = fileValidator;
        this.trelloParser = trelloParser;
        this.spreadsheetParser = spreadsheetParser;
        this.sanitizer = sanitizer;
        this.objectMapper = objectMapper;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.boardColumnRepository = boardColumnRepository;
        this.taskRepository = taskRepository;
        this.subtaskRepository = subtaskRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.activityLogServiceProvider = activityLogServiceProvider;
    }

    @Transactional(readOnly = true)
    public ImportPreviewResponse previewImport(
            UUID projectId,
            MultipartFile file,
            ImportSourceType requestedType,
            String mappingJson
    ) {
        projectAccessGuard.requireOwner(projectId);
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found");
        }

        ValidatedFile validated = fileValidator.validate(file, requestedType);
        ImportColumnMapping requestedMapping = parseMappingJson(mappingJson);

        List<BoardColumn> existingColumns = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        Set<String> existingColNamesLower = existingColumns.stream()
                .map(col -> col.getName().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        String defaultColName = existingColumns.isEmpty() ? "Backlog" : existingColumns.get(0).getName();

        if (validated.sourceType() == ImportSourceType.TRELLO_JSON) {
            ParsedTrelloBoard parsed = trelloParser.parse(validated.content(), existingColNamesLower);
            return buildPreviewResponse(
                    projectId, validated, List.of(), null,
                    parsed.skippedArchivedCount(), parsed.columns(), parsed.rows()
            );
        }

        Map<String, String> memberLookup = buildMemberUsernameLookup(projectId);
        ParsedSpreadsheet parsed = spreadsheetParser.parse(
                validated.content(),
                validated.sourceType(),
                requestedMapping,
                existingColNamesLower,
                defaultColName,
                memberLookup
        );

        return buildPreviewResponse(
                projectId,
                validated,
                parsed.detectedHeaders(),
                parsed.appliedMapping(),
                0,
                parsed.columns(),
                parsed.rows()
        );
    }

    @Transactional
    public ImportCommitResponse commitImport(UUID projectId, ImportCommitRequest request) {
        ProjectMember actor = projectAccessGuard.requireOwner(projectId);
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));

        List<BoardColumn> existingColumns = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        Map<String, BoardColumn> columnsByLower = new LinkedHashMap<>();
        int nextColumnPosition = 0;
        for (BoardColumn col : existingColumns) {
            columnsByLower.putIfAbsent(col.getName().toLowerCase(Locale.ROOT), col);
            nextColumnPosition = Math.max(nextColumnPosition, col.getPosition() + 1);
        }

        List<BoardColumn> newlyCreatedColumns = new ArrayList<>();
        if (request.columns() != null) {
            for (CommitColumnItem colItem : request.columns()) {
                String cleanName = sanitizeRequiredText(colItem.name(), MAX_COLUMN_NAME_LEN, "columns", "Column name");
                String key = cleanName.toLowerCase(Locale.ROOT);
                if (!columnsByLower.containsKey(key)) {
                    if (colItem.wipLimit() != null && colItem.wipLimit() <= 0) {
                        throw new BadRequestException(
                                "INVALID_WIP_LIMIT",
                                "WIP limit must be greater than 0",
                                List.of(new FieldErrorDetail("wipLimit", "WIP limit must be positive", "Min"))
                        );
                    }
                    BoardColumn col = new BoardColumn();
                    col.setProjectId(projectId);
                    col.setName(cleanName);
                    col.setPosition(nextColumnPosition++);
                    col.setWipLimit(colItem.wipLimit());
                    col.setDoneColumn(Boolean.TRUE.equals(colItem.isDoneColumn()) || isLikelyDoneColumn(cleanName));
                    BoardColumn savedCol = boardColumnRepository.save(col);
                    columnsByLower.put(key, savedCol);
                    newlyCreatedColumns.add(savedCol);
                }
            }
        }

        Map<String, User> memberUsersByLower = loadProjectMemberUsers(projectId);
        Map<UUID, Integer> nextPositionByColumn = computeNextTaskPositions(projectId);
        int nextTaskKeyNumber = findMaxTaskKeyNumber(projectId, project.getKeyPrefix()) + 1;
        String keyPrefix = normalizeKeyPrefix(project.getKeyPrefix());

        Instant now = Instant.now();
        List<Task> tasksToSave = new ArrayList<>(request.tasks().size());
        List<List<ImportSubtaskItem>> subtasksPerTask = new ArrayList<>(request.tasks().size());

        for (int i = 0; i < request.tasks().size(); i++) {
            CommitTaskItem item = request.tasks().get(i);
            String cleanTitle = sanitizeRequiredText(item.title(), MAX_TASK_TITLE_LEN, "tasks[" + i + "].title", "Task title");
            String cleanColName = sanitizeRequiredText(item.columnName(), MAX_COLUMN_NAME_LEN, "tasks[" + i + "].columnName", "Column name");

            String colKey = cleanColName.toLowerCase(Locale.ROOT);
            BoardColumn targetColumn = columnsByLower.get(colKey);
            if (targetColumn == null) {
                BoardColumn createdCol = new BoardColumn();
                createdCol.setProjectId(projectId);
                createdCol.setName(cleanColName);
                createdCol.setPosition(nextColumnPosition++);
                createdCol.setDoneColumn(isLikelyDoneColumn(cleanColName));
                targetColumn = boardColumnRepository.save(createdCol);
                columnsByLower.put(colKey, targetColumn);
                newlyCreatedColumns.add(targetColumn);
            }

            UUID assigneeId = resolveCommitAssigneeId(item.assigneeUsername(), memberUsersByLower, i);
            validateEstimateHours(item.estimateHours(), i);

            String cleanDesc = item.description() != null ? sanitizer.sanitize(item.description()).value() : null;
            if (cleanDesc != null && cleanDesc.isBlank()) {
                cleanDesc = null;
            }

            int pos = nextPositionByColumn.getOrDefault(targetColumn.getId(), 0);
            nextPositionByColumn.put(targetColumn.getId(), pos + 1);

            Task task = new Task();
            task.setProjectId(projectId);
            task.setColumnId(targetColumn.getId());
            task.setAssigneeId(assigneeId);
            task.setTaskKey(String.format("%s-%02d", keyPrefix, nextTaskKeyNumber++));
            task.setTitle(cleanTitle);
            task.setDescription(cleanDesc);
            task.setPriority(item.priority() != null ? item.priority() : TaskPriority.MEDIUM);
            task.setDueDate(item.dueDate());
            task.setEstimateHours(item.estimateHours());
            task.setPosition(pos);
            task.setBlocked(false);
            task.setCreatedByAi(false);
            task.setMovedToColumnAt(now);
            task.setCompletedAt(targetColumn.isDoneColumn() ? now : null);

            tasksToSave.add(task);
            subtasksPerTask.add(item.subtasks() != null ? item.subtasks() : List.of());
        }

        List<Task> savedTasks = taskRepository.saveAll(tasksToSave);
        List<Subtask> subtasksToSave = new ArrayList<>();
        for (int i = 0; i < savedTasks.size(); i++) {
            Task savedTask = savedTasks.get(i);
            List<ImportSubtaskItem> rawSubtasks = subtasksPerTask.get(i);
            for (int s = 0; s < rawSubtasks.size(); s++) {
                ImportSubtaskItem subItem = rawSubtasks.get(s);
                String cleanSubTitle = sanitizeRequiredText(
                        subItem.title(),
                        MAX_TASK_TITLE_LEN,
                        "tasks[" + i + "].subtasks[" + s + "].title",
                        "Subtask title"
                );
                Subtask subtask = new Subtask();
                subtask.setTaskId(savedTask.getId());
                subtask.setTitle(cleanSubTitle);
                subtask.setCompleted(subItem.completed());
                subtask.setPosition(s);
                subtasksToSave.add(subtask);
            }
        }
        if (!subtasksToSave.isEmpty()) {
            subtaskRepository.saveAll(subtasksToSave);
        }

        ImportSourceType effectiveSource = request.sourceType() != null ? request.sourceType() : ImportSourceType.CSV;
        recordImportActivity(projectId, actor.getUserId(), effectiveSource,
                newlyCreatedColumns.size(), savedTasks.size(), subtasksToSave.size());

        Map<UUID, User> usersById = memberUsersByLower.values().stream()
                .collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));

        List<ColumnResponse> columnResponses = newlyCreatedColumns.stream().map(ColumnResponse::from).toList();
        List<TaskResponse> taskResponses = savedTasks.stream()
                .map(t -> TaskResponse.from(t, t.getAssigneeId() != null ? usersById.get(t.getAssigneeId()) : null))
                .toList();
        List<String> createdKeys = savedTasks.stream().map(Task::getTaskKey).toList();

        return new ImportCommitResponse(
                projectId,
                effectiveSource,
                newlyCreatedColumns.size(),
                savedTasks.size(),
                subtasksToSave.size(),
                createdKeys,
                columnResponses,
                taskResponses
        );
    }

    private ImportColumnMapping parseMappingJson(String mappingJson) {
        if (mappingJson == null || mappingJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(mappingJson, ImportColumnMapping.class);
        } catch (Exception ex) {
            throw new BadRequestException(
                    "INVALID_MAPPING_JSON",
                    "Invalid column mapping JSON",
                    List.of(new FieldErrorDetail("mappingJson", "Malformed JSON mapping", "InvalidJson"))
            );
        }
    }

    private ImportPreviewResponse buildPreviewResponse(
            UUID projectId,
            ValidatedFile validated,
            List<String> detectedHeaders,
            ImportColumnMapping appliedMapping,
            int skippedArchivedCount,
            List<com.kancrew.board.dto.ImportPreviewColumn> columns,
            List<ImportPreviewRow> rows
    ) {
        int validCount = 0;
        int warningCount = 0;
        int invalidCount = 0;
        for (ImportPreviewRow row : rows) {
            if (row.valid()) {
                validCount++;
            } else {
                invalidCount++;
            }
            if (row.warnings() != null && !row.warnings().isEmpty()) {
                warningCount++;
            }
        }
        return new ImportPreviewResponse(
                projectId,
                validated.sourceType(),
                validated.fileName(),
                validated.content().length,
                detectedHeaders,
                appliedMapping,
                rows.size(),
                validCount,
                warningCount,
                invalidCount,
                skippedArchivedCount,
                columns,
                rows
        );
    }

    private Map<String, String> buildMemberUsernameLookup(UUID projectId) {
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        if (members.isEmpty()) {
            return Map.of();
        }
        Set<UUID> userIds = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        Map<String, String> lookup = new HashMap<>();
        for (User user : userRepository.findAllById(userIds)) {
            if (user.getUsername() != null) {
                lookup.put(user.getUsername().toLowerCase(Locale.ROOT), user.getUsername());
            }
            if (user.getEmail() != null && user.getUsername() != null) {
                lookup.put(user.getEmail().toLowerCase(Locale.ROOT), user.getUsername());
            }
        }
        return lookup;
    }

    private Map<String, User> loadProjectMemberUsers(UUID projectId) {
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        if (members.isEmpty()) {
            return Map.of();
        }
        Set<UUID> userIds = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        Map<String, User> result = new HashMap<>();
        for (User user : userRepository.findAllById(userIds)) {
            if (user.getUsername() != null) {
                result.put(user.getUsername().toLowerCase(Locale.ROOT), user);
            }
        }
        return result;
    }

    private UUID resolveCommitAssigneeId(String rawUsername, Map<String, User> memberUsersByLower, int rowIndex) {
        if (rawUsername == null || rawUsername.isBlank()) {
            return null;
        }
        String clean = sanitizer.sanitize(rawUsername).value();
        String normalized = clean != null ? clean.replaceFirst("^@+", "").toLowerCase(Locale.ROOT) : "";
        User member = memberUsersByLower.get(normalized);
        if (member == null) {
            throw new BadRequestException(
                    "INVALID_ASSIGNEE",
                    "Assignee '" + rawUsername + "' is not a member of this project",
                    List.of(new FieldErrorDetail("tasks[" + rowIndex + "].assigneeUsername",
                            "Assignee must belong to this project", "InvalidAssignee"))
            );
        }
        return member.getId();
    }

    private void validateEstimateHours(BigDecimal estimateHours, int rowIndex) {
        if (estimateHours == null) {
            return;
        }
        if (estimateHours.compareTo(BigDecimal.ZERO) < 0 || estimateHours.compareTo(new BigDecimal("999.99")) > 0) {
            throw new BadRequestException(
                    "INVALID_ESTIMATE_HOURS",
                    "Estimate hours must be between 0 and 999.99",
                    List.of(new FieldErrorDetail("tasks[" + rowIndex + "].estimateHours",
                            "Estimate hours must be between 0 and 999.99", "Range"))
            );
        }
    }

    private String sanitizeRequiredText(String raw, int maxLen, String field, String label) {
        SanitizedValue clean = sanitizer.sanitize(raw);
        String text = clean.value() != null ? clean.value() : "";
        if (text.isBlank() || text.length() > maxLen) {
            throw new BadRequestException(
                    "INVALID_IMPORT_DATA",
                    label + " must be between 1 and " + maxLen + " safe characters",
                    List.of(new FieldErrorDetail(field, label + " is invalid or empty after sanitization", "InvalidText"))
            );
        }
        return text;
    }

    private Map<UUID, Integer> computeNextTaskPositions(UUID projectId) {
        Map<UUID, Integer> map = new HashMap<>();
        for (Task t : taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId)) {
            int next = t.getPosition() + 1;
            map.merge(t.getColumnId(), next, Math::max);
        }
        return map;
    }

    private int findMaxTaskKeyNumber(UUID projectId, String keyPrefix) {
        String prefix = normalizeKeyPrefix(keyPrefix);
        Pattern pattern = Pattern.compile("^" + Pattern.quote(prefix) + "-(\\d+)$");
        int maxNum = 0;
        for (String existingKey : taskRepository.findTaskKeysByProjectId(projectId)) {
            if (existingKey == null) {
                continue;
            }
            Matcher m = pattern.matcher(existingKey);
            if (m.matches()) {
                try {
                    maxNum = Math.max(maxNum, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ignored) {
                    // Ignore malformed keys
                }
            }
        }
        return maxNum;
    }

    private String normalizeKeyPrefix(String keyPrefix) {
        return (keyPrefix == null || keyPrefix.isBlank()) ? "KC" : keyPrefix.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isLikelyDoneColumn(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("done") || lower.contains("completed") || lower.contains("hoàn thành") || lower.contains("hoàn tất");
    }

    private void recordImportActivity(
            UUID projectId,
            UUID actorUserId,
            ImportSourceType sourceType,
            int columnsCreated,
            int tasksCreated,
            int subtasksCreated
    ) {
        ActivityLogService service = activityLogServiceProvider.getIfAvailable();
        if (service != null) {
            service.record(
                    projectId,
                    null,
                    actorUserId,
                    ActivityActorType.USER,
                    "BOARD_IMPORTED",
                    Map.of(
                            "sourceType", sourceType.name(),
                            "columnsCreated", columnsCreated,
                            "tasksCreated", tasksCreated,
                            "subtasksCreated", subtasksCreated
                    )
            );
        }
    }
}
