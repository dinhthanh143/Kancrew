package com.kancrew.board;

import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.dto.CommentResponse;
import com.kancrew.board.dto.CreateCommentRequest;
import com.kancrew.board.dto.CreateSubtaskRequest;
import com.kancrew.board.dto.ReorderSubtasksRequest;
import com.kancrew.board.dto.SubtaskResponse;
import com.kancrew.board.dto.UpdateSubtaskRequest;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.notifications.AppNotification;
import com.kancrew.notifications.NotificationRepository;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubtaskAndCommentServiceTest {

    @Mock private SubtaskRepository subtaskRepository;
    @Mock private CommentRepository commentRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private ActivityLogService activityLogService;
    @Mock private ProjectAccessGuard projectAccessGuard;

    private SubtaskService subtaskService;
    private CommentService commentService;

    @BeforeEach
    void setUp() {
        subtaskService = new SubtaskService(
                subtaskRepository,
                taskRepository,
                activityLogService,
                projectAccessGuard
        );
        commentService = new CommentService(
                commentRepository,
                taskRepository,
                projectMemberRepository,
                userRepository,
                notificationRepository,
                activityLogService,
                projectAccessGuard
        );
    }

    @Test
    void subtaskCrudAndReorderMaintainPositionsAndPreventCrossTaskIdor() {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID s1Id = UUID.randomUUID();
        UUID s2Id = UUID.randomUUID();

        Task task = new Task();
        task.setId(taskId);
        task.setProjectId(projectId);
        task.setTaskKey("KC-01");

        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, actorId, ProjectRole.MEMBER));
        when(taskRepository.findByIdAndProjectId(taskId, projectId)).thenReturn(Optional.of(task));

        Subtask s1 = subtask(s1Id, taskId, "Step 1", 0, false);
        Subtask s2 = subtask(s2Id, taskId, "Step 2", 1, false);
        when(subtaskRepository.findByTaskIdOrderByPositionAsc(taskId))
                .thenReturn(List.of())
                .thenReturn(List.of(s1, s2))
                .thenReturn(List.of(s2));
        when(subtaskRepository.save(any(Subtask.class))).thenAnswer(inv -> {
            Subtask s = inv.getArgument(0);
            if (s.getId() == null) s.setId(s1Id);
            return s;
        });

        SubtaskResponse created = subtaskService.createSubtask(
                projectId, taskId, actorId, new CreateSubtaskRequest("  Write test  ")
        );
        assertThat(created.title()).isEqualTo("Write test");
        assertThat(created.position()).isEqualTo(0);

        when(subtaskRepository.findByIdAndTaskId(s1Id, taskId)).thenReturn(Optional.of(s1));
        SubtaskResponse toggled = subtaskService.updateSubtask(
                projectId, taskId, s1Id, new UpdateSubtaskRequest("Step 1 done", true)
        );
        assertThat(toggled.isCompleted()).isTrue();
        assertThat(toggled.title()).isEqualTo("Step 1 done");

        // Reorder with wrong set rejected
        assertThatThrownBy(() -> subtaskService.reorderSubtasks(
                projectId, taskId, new ReorderSubtasksRequest(List.of(s1Id))
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_SUBTASK_REORDER"));

        // Foreign subtask ID rejected cleanly
        UUID foreignId = UUID.randomUUID();
        when(subtaskRepository.findByIdAndTaskId(foreignId, taskId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> subtaskService.deleteSubtask(projectId, taskId, foreignId))
                .isInstanceOf(ResourceNotFoundException.class);

        subtaskService.deleteSubtask(projectId, taskId, s1Id);
        verify(subtaskRepository).delete(s1);
        assertThat(s2.getPosition()).isEqualTo(0);
    }

    @Test
    void commentParsesMentionsAndNotifiesOnlyOtherProjectMembersNotEmailsOrOutsiders() {
        UUID projectId = UUID.randomUUID();
        UUID taskId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        UUID teammateId = UUID.randomUUID();
        UUID outsiderId = UUID.randomUUID();

        Task task = new Task();
        task.setId(taskId);
        task.setProjectId(projectId);
        task.setTaskKey("KC-04");
        task.setTitle("Guard RBAC");

        User author = user(authorId, "dinhthanh", "Dinh Thanh");
        User teammate = user(teammateId, "minhanh", "Minh Anh");

        when(projectAccessGuard.requireEditor(projectId)).thenReturn(member(projectId, authorId, ProjectRole.OWNER));
        when(taskRepository.findByIdAndProjectId(taskId, projectId)).thenReturn(Optional.of(task));
        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId)).thenReturn(List.of(
                member(projectId, authorId, ProjectRole.OWNER),
                member(projectId, teammateId, ProjectRole.MEMBER)
        ));
        when(userRepository.findAllById(any())).thenReturn(List.of(author, teammate));
        when(commentRepository.save(any(TaskComment.class))).thenAnswer(inv -> {
            TaskComment c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        // Mentions: @minhanh (project member), @dinhthanh (self -> skipped), @outsider (not member -> skipped), test@email.vn (email -> ignored)
        CommentResponse saved = commentService.addComment(
                projectId,
                taskId,
                authorId,
                new CreateCommentRequest("Hi @minhanh, @dinhthanh and @outsider, send logs to test@kancrew.vn!")
        );

        assertThat(saved.authorUsername()).isEqualTo("dinhthanh");
        assertThat(saved.mentionedUsernames()).containsExactly("minhanh");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<AppNotification>> notifCaptor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(notifCaptor.capture());
        List<AppNotification> notifications = notifCaptor.getValue();
        assertThat(notifications).hasSize(1);
        assertThat(notifications.get(0).getUserId()).isEqualTo(teammateId);
        assertThat(notifications.get(0).getType()).isEqualTo("COMMENT_MENTION");
        assertThat(notifications.get(0).getUserId()).isNotEqualTo(outsiderId);

        verify(activityLogService).record(
                eq(projectId),
                eq(taskId),
                eq(authorId),
                eq(ActivityActorType.USER),
                eq("COMMENT_ADDED"),
                any()
        );
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private Subtask subtask(UUID id, UUID taskId, String title, int pos, boolean done) {
        Subtask s = new Subtask();
        s.setId(id);
        s.setTaskId(taskId);
        s.setTitle(title);
        s.setPosition(pos);
        s.setCompleted(done);
        return s;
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
}
