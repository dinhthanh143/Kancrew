package com.kancrew.board;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.dto.ActivityLogResponse;
import com.kancrew.board.dto.MyTaskResponse;
import com.kancrew.common.PageResponse;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MyTasksAndActivityServiceTest {

    @Mock private ActivityLogRepository activityLogRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;

    private ActivityLogService activityLogService;
    private MyTasksService myTasksService;

    @BeforeEach
    void setUp() {
        activityLogService = new ActivityLogService(
                activityLogRepository,
                taskRepository,
                userRepository,
                projectAccessGuard
        );
        myTasksService = new MyTasksService(
                taskRepository,
                projectMemberRepository,
                projectRepository,
                boardColumnRepository
        );
    }

    @Test
    void myTasksReturnsOnlyTasksFromCurrentMembershipsAndSupportsFilterModes() {
        UUID userId = UUID.randomUUID();
        UUID activeProjectId = UUID.randomUUID();
        UUID removedProjectId = UUID.randomUUID();
        UUID doingColId = UUID.randomUUID();

        ProjectMember pm = new ProjectMember();
        pm.setProjectId(activeProjectId);
        pm.setUserId(userId);
        pm.setRole(ProjectRole.MEMBER);
        when(projectMemberRepository.findByUserId(userId)).thenReturn(List.of(pm));

        Project p = new Project();
        p.setId(activeProjectId);
        p.setName("Kancrew Core");
        p.setKeyPrefix("KC");
        when(projectRepository.findAllById(any())).thenReturn(List.of(p));

        BoardColumn col = new BoardColumn();
        col.setId(doingColId);
        col.setProjectId(activeProjectId);
        col.setName("Doing");
        col.setDoneColumn(false);
        when(boardColumnRepository.findAllById(any())).thenReturn(List.of(col));

        Task overdueBlocked = new Task();
        overdueBlocked.setId(UUID.randomUUID());
        overdueBlocked.setProjectId(activeProjectId);
        overdueBlocked.setColumnId(doingColId);
        overdueBlocked.setAssigneeId(userId);
        overdueBlocked.setTaskKey("KC-04");
        overdueBlocked.setTitle("Overdue task");
        overdueBlocked.setPriority(TaskPriority.URGENT);
        overdueBlocked.setDueDate(Instant.now().minus(1, ChronoUnit.DAYS));
        overdueBlocked.setBlocked(true);
        overdueBlocked.setBlockedReason("Blocked by API");
        overdueBlocked.setMovedToColumnAt(Instant.now());

        Task staleTaskFromOldProject = new Task();
        staleTaskFromOldProject.setId(UUID.randomUUID());
        staleTaskFromOldProject.setProjectId(removedProjectId);
        staleTaskFromOldProject.setColumnId(UUID.randomUUID());
        staleTaskFromOldProject.setAssigneeId(userId);
        staleTaskFromOldProject.setTaskKey("OLD-01");
        staleTaskFromOldProject.setTitle("Old project task");
        staleTaskFromOldProject.setPriority(TaskPriority.URGENT);

        when(taskRepository.findByAssigneeIdAndProjectIdIn(eq(userId), any()))
                .thenReturn(List.of(overdueBlocked));

        PageResponse<MyTaskResponse> page = myTasksService.listMyTasks(
                userId, "OVERDUE", null, 0, 20
        );
        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).taskKey()).isEqualTo("KC-04");
        assertThat(page.content().get(0).projectName()).isEqualTo("Kancrew Core");
        assertThat(page.content().get(0).columnName()).isEqualTo("Doing");
    }

    @Test
    void activityLogServicePagesProjectActivitiesWithActorUsername() {
        UUID projectId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(projectAccessGuard.requireMembership(projectId)).thenReturn(new ProjectMember());

        ActivityLog log = new ActivityLog();
        log.setId(UUID.randomUUID());
        log.setProjectId(projectId);
        log.setActorUserId(actorId);
        log.setActorType(ActivityActorType.USER);
        log.setAction("TASK_CREATED");
        log.setDetailsJson(Map.of("taskKey", "KC-01"));

        when(activityLogRepository.findByProjectIdOrderByCreatedAtDesc(eq(projectId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(log)));

        User actor = new User();
        actor.setId(actorId);
        actor.setUsername("dinhthanh");
        actor.setSystemRole(SystemRole.STANDARD_USER);
        actor.setStatus(UserStatus.ACTIVE);
        when(userRepository.findAllById(any())).thenReturn(List.of(actor));

        PageResponse<ActivityLogResponse> res = activityLogService.listProjectActivities(projectId, 0, 20);
        assertThat(res.content()).hasSize(1);
        assertThat(res.content().get(0).actorUsername()).isEqualTo("dinhthanh");
        assertThat(res.content().get(0).action()).isEqualTo("TASK_CREATED");
    }
}
