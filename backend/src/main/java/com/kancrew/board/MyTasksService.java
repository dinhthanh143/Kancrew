package com.kancrew.board;

import com.kancrew.board.dto.MyTaskResponse;
import com.kancrew.common.PageResponse;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MyTasksService {

    private final TaskRepository taskRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepository projectRepository;
    private final BoardColumnRepository boardColumnRepository;

    public MyTasksService(
            TaskRepository taskRepository,
            ProjectMemberRepository projectMemberRepository,
            ProjectRepository projectRepository,
            BoardColumnRepository boardColumnRepository
    ) {
        this.taskRepository = taskRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.projectRepository = projectRepository;
        this.boardColumnRepository = boardColumnRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<MyTaskResponse> listMyTasks(
            UUID currentUserId,
            String filterMode,
            String query,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));

        // Dual-Scope RBAC: only return tasks in projects where the user is currently a member
        List<UUID> memberProjectIds = projectMemberRepository.findByUserId(currentUserId).stream()
                .map(ProjectMember::getProjectId)
                .distinct()
                .toList();
        if (memberProjectIds.isEmpty()) {
            return PageResponse.from(new PageImpl<>(List.of(), PageRequest.of(safePage, safeSize), 0));
        }

        List<Task> assignedTasks = taskRepository.findByAssigneeIdAndProjectIdIn(currentUserId, memberProjectIds);
        if (assignedTasks.isEmpty()) {
            return PageResponse.from(new PageImpl<>(List.of(), PageRequest.of(safePage, safeSize), 0));
        }

        Set<UUID> projectIds = assignedTasks.stream().map(Task::getProjectId).collect(Collectors.toSet());
        Map<UUID, Project> projects = projectRepository.findAllById(projectIds).stream()
                .collect(Collectors.toMap(Project::getId, Function.identity()));

        Set<UUID> columnIds = assignedTasks.stream().map(Task::getColumnId).collect(Collectors.toSet());
        Map<UUID, BoardColumn> columns = boardColumnRepository.findAllById(columnIds).stream()
                .collect(Collectors.toMap(BoardColumn::getId, Function.identity()));

        Instant now = Instant.now();
        String mode = filterMode != null ? filterMode.trim().toUpperCase(Locale.ROOT) : "ALL";
        String q = (query != null && !query.isBlank()) ? query.trim().toLowerCase(Locale.ROOT) : null;

        List<MyTaskResponse> filtered = assignedTasks.stream()
                .filter(task -> matchesMode(task, mode, now))
                .filter(task -> q == null
                        || task.getTitle().toLowerCase(Locale.ROOT).contains(q)
                        || task.getTaskKey().toLowerCase(Locale.ROOT).contains(q))
                .sorted(Comparator.comparing(Task::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Task::getMovedToColumnAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(task -> toResponse(task, projects.get(task.getProjectId()), columns.get(task.getColumnId())))
                .toList();

        int fromIdx = Math.min(safePage * safeSize, filtered.size());
        int toIdx = Math.min(fromIdx + safeSize, filtered.size());
        List<MyTaskResponse> slice = filtered.subList(fromIdx, toIdx);
        return PageResponse.from(new PageImpl<>(slice, PageRequest.of(safePage, safeSize), filtered.size()));
    }

    private boolean matchesMode(Task task, String mode, Instant now) {
        return switch (mode) {
            case "OVERDUE" -> task.getCompletedAt() == null
                    && task.getDueDate() != null
                    && task.getDueDate().isBefore(now);
            case "BLOCKED" -> task.isBlocked();
            case "URGENT_HIGH" -> task.getPriority() == TaskPriority.URGENT || task.getPriority() == TaskPriority.HIGH;
            default -> true;
        };
    }

    private MyTaskResponse toResponse(Task task, Project project, BoardColumn column) {
        return new MyTaskResponse(
                task.getId(),
                task.getProjectId(),
                project != null ? project.getName() : "Project",
                project != null ? project.getKeyPrefix() : "KC",
                task.getColumnId(),
                column != null ? column.getName() : "Column",
                column != null && column.isDoneColumn(),
                task.getTaskKey(),
                task.getTitle(),
                task.getPriority(),
                task.getDueDate(),
                task.getEstimateHours(),
                task.isBlocked(),
                task.getBlockedReason(),
                task.getMovedToColumnAt(),
                task.getCompletedAt()
        );
    }
}
