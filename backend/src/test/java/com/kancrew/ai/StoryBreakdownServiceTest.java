package com.kancrew.ai;

import com.kancrew.ai.StoryBreakdownService.LlmBreakdownEnvelope;
import com.kancrew.ai.StoryBreakdownService.LlmTaskItem;
import com.kancrew.ai.dto.CreateUserStoryRequest;
import com.kancrew.ai.dto.StoryBreakdownConfirmRequest;
import com.kancrew.ai.dto.StoryBreakdownConfirmRequest.ConfirmTaskItem;
import com.kancrew.ai.dto.StoryBreakdownPreviewRequest;
import com.kancrew.ai.dto.StoryBreakdownPreviewResponse;
import com.kancrew.ai.dto.UserStoryResponse;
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
import com.kancrew.board.dto.TaskResponse;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.config.AiProperties;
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
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoryBreakdownServiceTest {

    @Mock private UserStoryRepository userStoryRepository;
    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private LlmClientService llmClientService;
    @Mock private ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Mock private ActivityLogService activityLogService;

    private StoryBreakdownService service;

    @BeforeEach
    void setUp() {
        AiProperties props = new AiProperties();
        props.setModel("gemini-2.5-flash");
        service = new StoryBreakdownService(
                userStoryRepository,
                boardColumnRepository,
                taskRepository,
                projectRepository,
                projectMemberRepository,
                userRepository,
                projectAccessGuard,
                llmClientService,
                props,
                activityLogServiceProvider
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void previewBreakdownMapsValidSuggestionsIgnoresHallucinatedAssigneeAndHandlesFallback() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        UUID todoColId = UUID.randomUUID();
        UUID doneColId = UUID.randomUUID();

        ProjectMember editor = member(projectId, userId, ProjectRole.MEMBER);
        when(projectAccessGuard.requireEditor(projectId)).thenReturn(editor);

        UserStory story = new UserStory();
        story.setId(storyId);
        story.setProjectId(projectId);
        story.setTitle("Dual-Scope RBAC");
        story.setDescription("Prevent IDOR");
        when(userStoryRepository.findByIdAndProjectId(storyId, projectId)).thenReturn(Optional.of(story));

        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(
                column(projectId, doneColId, "Done", 0, true),
                column(projectId, todoColId, "To Do", 1, false)
        ));

        User realMember = user(userId, "minhanh");
        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId)).thenReturn(List.of(editor));
        when(userRepository.findAllById(any())).thenReturn(List.of(realMember));

        when(llmClientService.execute(any(LlmExecutionRequest.class))).thenReturn(
                LlmExecutionResult.success(
                        false,
                        200,
                        120,
                        350,
                        null,
                        new LlmBreakdownEnvelope(List.of(
                                new LlmTaskItem("Implement Filter", "Check membership", "URGENT", 4.0, "@minhanh"),
                                new LlmTaskItem("Test Security", "IDOR matrix", "HIGH", 3.0, "@outsider_hallucinated")
                        ))
                )
        );

        StoryBreakdownPreviewResponse preview = service.previewBreakdown(
                projectId,
                new StoryBreakdownPreviewRequest(storyId, null, null, "Split into BE/QA")
        );

        assertThat(preview.usedFallback()).isFalse();
        assertThat(preview.drafts()).hasSize(2);
        assertThat(preview.drafts().get(0).columnId()).isEqualTo(todoColId);
        assertThat(preview.drafts().get(0).assigneeId()).isEqualTo(userId);
        assertThat(preview.drafts().get(0).suggestedAssigneeUsername()).isEqualTo("minhanh");
        // Hallucinated non-member username must NOT be mapped
        assertThat(preview.drafts().get(1).assigneeId()).isNull();
        assertThat(preview.drafts().get(1).suggestedAssigneeUsername()).isNull();

        // Fallback mode returns allowManualEntry=true & empty drafts
        when(llmClientService.execute(any(LlmExecutionRequest.class))).thenReturn(
                LlmExecutionResult.fallback("LLM_MALFORMED_JSON", "Invalid JSON", 100, 50, 900, new LlmBreakdownEnvelope(List.of()))
        );
        StoryBreakdownPreviewResponse fallback = service.previewBreakdown(
                projectId,
                new StoryBreakdownPreviewRequest(null, "Manual story", null, null)
        );
        assertThat(fallback.usedFallback()).isTrue();
        assertThat(fallback.allowManualEntry()).isTrue();
        assertThat(fallback.drafts()).isEmpty();
        assertThat(fallback.fallbackReason()).contains("thủ công");
    }

    @Test
    void confirmBreakdownPersistsAiTasksInTransactionAndEnforcesAntiIdor() throws NoSuchMethodException {
        Method confirmMethod = StoryBreakdownService.class.getMethod("confirmBreakdown", UUID.class, StoryBreakdownConfirmRequest.class);
        assertThat(confirmMethod.isAnnotationPresent(Transactional.class)).isTrue();

        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID storyId = UUID.randomUUID();
        UUID todoColId = UUID.randomUUID();
        UUID foreignColId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        ProjectMember owner = member(projectId, userId, ProjectRole.OWNER);
        when(projectAccessGuard.requireEditor(projectId)).thenReturn(owner);

        Project project = new Project();
        project.setId(projectId);
        project.setKeyPrefix("KC");
        project.setStatus(ProjectStatus.ACTIVE);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        UserStory story = new UserStory();
        story.setId(storyId);
        story.setProjectId(projectId);
        when(userStoryRepository.findByIdAndProjectId(storyId, projectId)).thenReturn(Optional.of(story));

        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId))
                .thenReturn(List.of(column(projectId, todoColId, "To Do", 0, false)));
        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId)).thenReturn(List.of(owner));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(userId, "dinhthanh")));

        // Foreign column rejected
        assertThatThrownBy(() -> service.confirmBreakdown(
                projectId,
                new StoryBreakdownConfirmRequest(
                        storyId,
                        List.of(new ConfirmTaskItem("Task 1", "Desc", TaskPriority.HIGH, BigDecimal.valueOf(2), foreignColId, userId))
                )
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_COLUMN"));

        // Outsider assignee rejected
        assertThatThrownBy(() -> service.confirmBreakdown(
                projectId,
                new StoryBreakdownConfirmRequest(
                        storyId,
                        List.of(new ConfirmTaskItem("Task 1", "Desc", TaskPriority.HIGH, BigDecimal.valueOf(2), todoColId, outsiderId))
                )
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_ASSIGNEE"));

        verify(taskRepository, never()).saveAll(anyList());

        // Valid confirm saves AI tasks and logs ActivityActorType.AI
        when(taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId)).thenReturn(List.of());
        when(taskRepository.findTaskKeysByProjectId(projectId)).thenReturn(List.of("KC-09"));
        when(taskRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<Task> list = inv.getArgument(0);
            for (Task t : list) {
                t.setId(UUID.randomUUID());
            }
            return list;
        });
        when(activityLogServiceProvider.getIfAvailable()).thenReturn(activityLogService);

        List<TaskResponse> created = service.confirmBreakdown(
                projectId,
                new StoryBreakdownConfirmRequest(
                        storyId,
                        List.of(
                                new ConfirmTaskItem("Build API", "Desc", TaskPriority.HIGH, BigDecimal.valueOf(3), todoColId, userId),
                                new ConfirmTaskItem("Write Tests", null, TaskPriority.MEDIUM, BigDecimal.valueOf(2), todoColId, null)
                        )
                )
        );

        assertThat(created).hasSize(2);
        assertThat(created.get(0).taskKey()).isEqualTo("KC-10");
        assertThat(created.get(0).createdByAi()).isTrue();
        assertThat(created.get(0).storyId()).isEqualTo(storyId);
        assertThat(created.get(1).taskKey()).isEqualTo("KC-11");
        verify(activityLogService).record(eq(projectId), any(), eq(userId), eq(ActivityActorType.AI), eq("AI_TASKS_CREATED"), any());
    }

    @Test
    void createStoryCreatesStoryForProjectEditor() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, userId, ProjectRole.MEMBER));
        Project project = new Project();
        project.setId(projectId);
        project.setStatus(ProjectStatus.ACTIVE);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userStoryRepository.save(any(UserStory.class))).thenAnswer(inv -> {
            UserStory s = inv.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });

        UserStoryResponse created = service.createStory(
                projectId,
                new CreateUserStoryRequest("  New Feature  ", "Desc", "- Criteria 1", TaskPriority.HIGH)
        );
        assertThat(created.title()).isEqualTo("New Feature");
        assertThat(created.priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(created.createdBy()).isEqualTo(userId);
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
