package com.kancrew.board;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.dto.CreateTaskRequest;
import com.kancrew.board.dto.MoveTaskRequest;
import com.kancrew.board.dto.TaskFilterParams;
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.board.dto.UpdateTaskRequest;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock private TaskRepository taskRepository;
    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private ObjectProvider<ActivityLogService> activityLogServiceProvider;

    private TaskService taskService;

    @BeforeEach
    void setUp() {
        taskService = new TaskService(
                taskRepository,
                boardColumnRepository,
                projectRepository,
                projectMemberRepository,
                userRepository,
                projectAccessGuard,
                activityLogServiceProvider
        );
    }

    @Test
    void createTaskGeneratesNextKeyEnforcesBlockedReasonAndDoneTimestamp() {
        UUID projectId = UUID.randomUUID();
        UUID doneColId = UUID.randomUUID();
        UUID assigneeId = UUID.randomUUID();

        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, ProjectRole.MEMBER));

        Project project = new Project();
        project.setId(projectId);
        project.setKeyPrefix("KC");
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        BoardColumn doneCol = column(projectId, doneColId, "Done", 4, true);
        when(boardColumnRepository.findByIdAndProjectId(doneColId, projectId)).thenReturn(Optional.of(doneCol));
        when(projectMemberRepository.existsByProjectIdAndUserId(projectId, assigneeId)).thenReturn(true);
        when(taskRepository.findTaskKeysByProjectId(projectId)).thenReturn(List.of("KC-01", "KC-04"));
        when(taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, doneColId)).thenReturn(List.of());
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });

        User assignee = user(assigneeId, "minhanh", "Minh Anh");
        when(userRepository.findAllById(any())).thenReturn(List.of(assignee));

        TaskResponse created = taskService.createTask(
                projectId,
                new CreateTaskRequest(
                        doneColId, null, assigneeId, "  Ship RBAC  ", "Done desc",
                        TaskPriority.HIGH, null, BigDecimal.valueOf(3.5),
                        true, "Waiting for deploy window"
                )
        );

        assertThat(created.taskKey()).isEqualTo("KC-05");
        assertThat(created.title()).isEqualTo("Ship RBAC");
        assertThat(created.completedAt()).isNotNull();
        assertThat(created.isBlocked()).isTrue();
        assertThat(created.assigneeUsername()).isEqualTo("minhanh");

        // Blocked without >= 5 char reason -> 400
        assertThatThrownBy(() -> taskService.createTask(
                projectId,
                new CreateTaskRequest(doneColId, null, null, "Blocked", null, null, null, null, true, "abc")
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("BLOCKED_REASON_REQUIRED"));
    }

    @Test
    void createAndUpdateRejectNonMemberAssigneeAndForeignColumn() {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();
        UUID foreignColId = UUID.randomUUID();

        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, ProjectRole.OWNER));
        when(boardColumnRepository.findByIdAndProjectId(foreignColId, projectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> taskService.createTask(
                projectId,
                new CreateTaskRequest(foreignColId, null, null, "Task", null, null, null, null, false, null)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_COLUMN"));

        when(boardColumnRepository.findByIdAndProjectId(colId, projectId))
                .thenReturn(Optional.of(column(projectId, colId, "To Do", 1, false)));
        when(projectMemberRepository.existsByProjectIdAndUserId(projectId, outsiderId)).thenReturn(false);

        assertThatThrownBy(() -> taskService.createTask(
                projectId,
                new CreateTaskRequest(colId, null, outsiderId, "Task", null, null, null, null, false, null)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_ASSIGNEE"));

        // Update toggling blocked=true without valid reason -> 400
        UUID taskId = UUID.randomUUID();
        Task existing = task(projectId, colId, taskId, "KC-01", "Existing", TaskPriority.MEDIUM, 0);
        when(taskRepository.findByIdAndProjectId(taskId, projectId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> taskService.updateTask(
                projectId, taskId,
                new UpdateTaskRequest(null, null, null, null, null, null, null, false, true, "  ", null)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("BLOCKED_REASON_REQUIRED"));
    }

    @Test
    void moveTaskUpdatesMovedAtSetsOrClearsCompletedAtAndPreservesMovedAtWithinSameColumn() {
        UUID projectId = UUID.randomUUID();
        UUID todoColId = UUID.randomUUID();
        UUID doneColId = UUID.randomUUID();

        BoardColumn todoCol = column(projectId, todoColId, "To Do", 1, false);
        BoardColumn doneCol = column(projectId, doneColId, "Done", 4, true);

        UUID taskAId = UUID.randomUUID();
        UUID taskBId = UUID.randomUUID();
        Instant initialMovedAt = Instant.now().minus(3, ChronoUnit.DAYS);

        Task taskA = task(projectId, todoColId, taskAId, "KC-01", "Card A", TaskPriority.MEDIUM, 0);
        taskA.setMovedToColumnAt(initialMovedAt);
        Task taskB = task(projectId, todoColId, taskBId, "KC-02", "Card B", TaskPriority.HIGH, 1);
        taskB.setMovedToColumnAt(initialMovedAt);

        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, ProjectRole.MEMBER));
        when(taskRepository.findByIdAndProjectId(taskAId, projectId)).thenReturn(Optional.of(taskA));
        when(boardColumnRepository.findByIdAndProjectId(todoColId, projectId)).thenReturn(Optional.of(todoCol));
        when(boardColumnRepository.findByIdAndProjectId(doneColId, projectId)).thenReturn(Optional.of(doneCol));
        when(taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, todoColId))
                .thenReturn(List.of(taskA, taskB))
                .thenReturn(List.of(taskA, taskB))
                .thenReturn(List.of(taskB));
        when(taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(projectId, doneColId))
                .thenReturn(List.of())
                .thenReturn(List.of(taskA));

        // 1. Same-column reorder keeps movedToColumnAt intact
        TaskResponse sameColMoved = taskService.moveTask(projectId, taskAId, new MoveTaskRequest(todoColId, 1));
        assertThat(sameColMoved.position()).isEqualTo(1);
        assertThat(sameColMoved.movedToColumnAt()).isEqualTo(initialMovedAt);
        assertThat(sameColMoved.completedAt()).isNull();

        // 2. Move into Done column sets movedToColumnAt & completedAt
        TaskResponse movedToDone = taskService.moveTask(projectId, taskAId, new MoveTaskRequest(doneColId, 0));
        assertThat(movedToDone.columnId()).isEqualTo(doneColId);
        assertThat(movedToDone.completedAt()).isNotNull();
        assertThat(movedToDone.movedToColumnAt()).isAfter(initialMovedAt);

        // 3. Move out of Done column back to To Do clears completedAt
        TaskResponse movedBack = taskService.moveTask(projectId, taskAId, new MoveTaskRequest(todoColId, 0));
        assertThat(movedBack.columnId()).isEqualTo(todoColId);
        assertThat(movedBack.completedAt()).isNull();
    }

    @Test
    void listTasksFiltersServerSideBySearchAssigneeUsernamePriorityOverdueAndBlocked() {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID namId = UUID.randomUUID();

        when(projectAccessGuard.requireMembership(projectId)).thenReturn(member(projectId, ProjectRole.VIEWER));
        User nam = user(namId, "hoangnam", "Hoang Nam");
        when(userRepository.findAllById(any())).thenReturn(List.of(nam));

        Task overdueBlocked = task(projectId, colId, UUID.randomUUID(), "KC-04", "Fix auth guard", TaskPriority.URGENT, 0);
        overdueBlocked.setAssigneeId(namId);
        overdueBlocked.setDueDate(Instant.now().minus(1, ChronoUnit.DAYS));
        overdueBlocked.setBlocked(true);
        overdueBlocked.setBlockedReason("Waiting for spec");

        Task normal = task(projectId, colId, UUID.randomUUID(), "KC-05", "Style card", TaskPriority.LOW, 1);
        normal.setDueDate(Instant.now().plus(3, ChronoUnit.DAYS));

        when(taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId))
                .thenReturn(List.of(overdueBlocked, normal));

        List<TaskResponse> filtered = taskService.listTasks(
                projectId,
                new TaskFilterParams("auth", "@hoangnam", null, TaskPriority.URGENT, true, true)
        );
        assertThat(filtered).hasSize(1);
        assertThat(filtered.get(0).taskKey()).isEqualTo("KC-04");
    }

    private ProjectMember member(UUID projectId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(UUID.randomUUID());
        pm.setRole(role);
        return pm;
    }

    private BoardColumn column(UUID projectId, UUID colId, String name, int pos, boolean done) {
        BoardColumn c = new BoardColumn();
        c.setId(colId);
        c.setProjectId(projectId);
        c.setName(name);
        c.setPosition(pos);
        c.setDoneColumn(done);
        return c;
    }

    private User user(UUID id, String username, String fullName) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setFullName(fullName);
        u.setSystemRole(SystemRole.STANDARD_USER);
        u.setStatus(UserStatus.ACTIVE);
        return u;
    }

    private Task task(UUID projectId, UUID colId, UUID id, String key, String title, TaskPriority priority, int pos) {
        Task t = new Task();
        t.setId(id);
        t.setProjectId(projectId);
        t.setColumnId(colId);
        t.setTaskKey(key);
        t.setTitle(title);
        t.setPriority(priority);
        t.setPosition(pos);
        t.setMovedToColumnAt(Instant.now());
        return t;
    }
}
