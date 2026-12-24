package com.kancrew.ai;

import com.kancrew.ai.BoardCopilotService.LlmCopilotOutput;
import com.kancrew.ai.dto.CopilotActionProposalResponse;
import com.kancrew.ai.dto.CopilotConfirmRequest;
import com.kancrew.ai.dto.CopilotConfirmResponse;
import com.kancrew.ai.dto.CopilotProposeRequest;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.ActivityActorType;
import com.kancrew.board.ActivityLogService;
import com.kancrew.board.BoardColumn;
import com.kancrew.board.BoardColumnRepository;
import com.kancrew.board.Task;
import com.kancrew.board.TaskPriority;
import com.kancrew.board.TaskRepository;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BoardCopilotServiceTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private LlmClientService llmClientService;
    @Mock private ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Mock private ActivityLogService activityLogService;

    private BoardCopilotService service;

    @BeforeEach
    void setUp() {
        service = new BoardCopilotService(
                projectRepository,
                projectMemberRepository,
                userRepository,
                boardColumnRepository,
                taskRepository,
                projectAccessGuard,
                llmClientService,
                activityLogServiceProvider
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void proposeNeverWritesDbAndMarksWriteActionNotAllowedForViewer() {
        UUID projectId = UUID.randomUUID();
        UUID viewerId = UUID.randomUUID();
        UUID devId = UUID.randomUUID();
        UUID todoId = UUID.randomUUID();

        ProjectMember viewer = member(projectId, viewerId, ProjectRole.VIEWER);
        ProjectMember dev = member(projectId, devId, ProjectRole.MEMBER);
        when(projectAccessGuard.requireMembership(projectId)).thenReturn(viewer);
        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId))
                .thenReturn(List.of(column(projectId, todoId, "To Do", 0, false)));
        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId)).thenReturn(List.of(viewer, dev));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(viewerId, "vanquy"), user(devId, "hoangnam")));
        when(taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId)).thenReturn(List.of());

        when(llmClientService.execute(any(LlmExecutionRequest.class))).thenReturn(
                LlmExecutionResult.success(
                        false, 120, 60, 200, null,
                        new LlmCopilotOutput(
                                "CREATE_TASK", "Tạo task gấp cho @hoangnam", null,
                                "Fix prod bug", "Urgent patch", "URGENT", "To Do", "@hoangnam", null
                        )
                )
        );

        CopilotActionProposalResponse proposal = service.propose(
                projectId,
                new CopilotProposeRequest("Tạo card URGENT cho @hoangnam")
        );

        assertThat(proposal.actionType()).isEqualTo(CopilotActionType.CREATE_TASK);
        assertThat(proposal.requiresConfirmation()).isTrue();
        assertThat(proposal.allowedForCurrentUser()).isFalse();
        assertThat(proposal.assigneeId()).isEqualTo(devId);
        assertThat(proposal.targetColumnId()).isEqualTo(todoId);
        assertThat(proposal.summary()).contains("VIEWER");
        verify(taskRepository, never()).save(any(Task.class));

        // Fallback returns safe read-only QUERY_SUMMARY
        when(llmClientService.execute(any(LlmExecutionRequest.class))).thenReturn(
                LlmExecutionResult.fallback(
                        "LLM_MALFORMED_JSON", "Bad JSON", 50, 20, 500,
                        new LlmCopilotOutput("QUERY_SUMMARY", "Không hiểu lệnh.", null, null, null, null, null, null, null)
                )
        );
        CopilotActionProposalResponse fallback = service.propose(projectId, new CopilotProposeRequest("???"));
        assertThat(fallback.usedFallback()).isTrue();
        assertThat(fallback.actionType()).isEqualTo(CopilotActionType.QUERY_SUMMARY);
        assertThat(fallback.requiresConfirmation()).isFalse();
    }

    @Test
    void confirmExecutesWhitelistedActionsEnforcesBlockedReasonAndLogsAiActor() throws NoSuchMethodException {
        Method confirmMethod = BoardCopilotService.class.getMethod("confirm", UUID.class, CopilotConfirmRequest.class);
        assertThat(confirmMethod.isAnnotationPresent(Transactional.class)).isTrue();

        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID todoId = UUID.randomUUID();
        UUID doneId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();

        ProjectMember owner = member(projectId, ownerId, ProjectRole.OWNER);
        Project project = new Project();
        project.setId(projectId);
        project.setKeyPrefix("KC");
        project.setStatus(ProjectStatus.ACTIVE);

        BoardColumn todoCol = column(projectId, todoId, "To Do", 0, false);
        BoardColumn doneCol = column(projectId, doneId, "Done", 1, true);
        Task existingTask = new Task();
        existingTask.setId(taskId);
        existingTask.setProjectId(projectId);
        existingTask.setColumnId(todoId);
        existingTask.setTaskKey("KC-04");
        existingTask.setTitle("Existing Task");
        existingTask.setPriority(TaskPriority.HIGH);

        when(projectAccessGuard.requireEditor(projectId)).thenReturn(owner);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(boardColumnRepository.findByIdAndProjectId(todoId, projectId)).thenReturn(Optional.of(todoCol));
        when(boardColumnRepository.findByIdAndProjectId(doneId, projectId)).thenReturn(Optional.of(doneCol));
        when(taskRepository.findByIdAndProjectId(taskId, projectId)).thenReturn(Optional.of(existingTask));
        when(taskRepository.findByProjectIdAndColumnIdOrderByPositionAsc(eq(projectId), any())).thenReturn(List.of());
        when(taskRepository.findTaskKeysByProjectId(projectId)).thenReturn(List.of("KC-04"));
        when(taskRepository.save(any(Task.class))).thenAnswer(inv -> {
            Task t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            return t;
        });
        when(projectMemberRepository.existsByProjectIdAndUserId(projectId, ownerId)).thenReturn(true);
        when(userRepository.findById(ownerId)).thenReturn(Optional.of(user(ownerId, "dinhthanh")));
        when(activityLogServiceProvider.getIfAvailable()).thenReturn(activityLogService);

        // QUERY_SUMMARY rejected on /confirm
        assertThatThrownBy(() -> service.confirm(
                projectId,
                new CopilotConfirmRequest(CopilotActionType.QUERY_SUMMARY, null, null, null, null, null, null, null)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("READ_ONLY_ACTION"));

        // FLAG_BLOCKED with short reason rejected
        assertThatThrownBy(() -> service.confirm(
                projectId,
                new CopilotConfirmRequest(CopilotActionType.FLAG_BLOCKED, taskId, null, null, null, null, null, "no")
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("BLOCKED_REASON_REQUIRED"));

        // CREATE_TASK
        CopilotConfirmResponse created = service.confirm(
                projectId,
                new CopilotConfirmRequest(CopilotActionType.CREATE_TASK, null, "New Copilot Task", "Desc", TaskPriority.URGENT, todoId, ownerId, null)
        );
        assertThat(created.affectedTask().taskKey()).isEqualTo("KC-05");
        assertThat(created.affectedTask().createdByAi()).isTrue();

        // MOVE_TASK to Done sets completedAt
        CopilotConfirmResponse moved = service.confirm(
                projectId,
                new CopilotConfirmRequest(CopilotActionType.MOVE_TASK, taskId, null, null, null, doneId, null, null)
        );
        assertThat(moved.affectedTask().completedAt()).isNotNull();

        // FLAG_BLOCKED valid
        CopilotConfirmResponse blocked = service.confirm(
                projectId,
                new CopilotConfirmRequest(CopilotActionType.FLAG_BLOCKED, taskId, null, null, null, null, null, "Waiting for QA sign-off")
        );
        assertThat(blocked.affectedTask().isBlocked()).isTrue();
        assertThat(blocked.affectedTask().blockedReason()).isEqualTo("Waiting for QA sign-off");

        verify(activityLogService).record(eq(projectId), eq(taskId), eq(ownerId), eq(ActivityActorType.AI), eq("COPILOT_FLAG_BLOCKED"), any());
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private BoardColumn column(UUID projectId, UUID id, String name, int pos, boolean done) {
        BoardColumn col = new BoardColumn();
        col.setId(id);
        col.setProjectId(projectId);
        col.setName(name);
        col.setPosition(pos);
        col.setDoneColumn(done);
        return col;
    }

    private User user(UUID id, String username) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setFullName(username);
        u.setEmail(username + "@kancrew.vn");
        u.setSystemRole(SystemRole.STANDARD_USER);
        return u;
    }
}
