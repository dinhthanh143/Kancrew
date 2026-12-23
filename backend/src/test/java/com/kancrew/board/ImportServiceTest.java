package com.kancrew.board;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.dto.ImportCommitRequest;
import com.kancrew.board.dto.ImportCommitRequest.CommitColumnItem;
import com.kancrew.board.dto.ImportCommitRequest.CommitTaskItem;
import com.kancrew.board.dto.ImportCommitResponse;
import com.kancrew.board.dto.ImportPreviewResponse;
import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.board.dto.ImportSubtaskItem;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
class ImportServiceTest {

    @Mock private ProjectRepository projectRepository;
    @Mock private ProjectMemberRepository projectMemberRepository;
    @Mock private UserRepository userRepository;
    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private TaskRepository taskRepository;
    @Mock private SubtaskRepository subtaskRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;
    @Mock private ObjectProvider<ActivityLogService> activityLogServiceProvider;
    @Mock private ActivityLogService activityLogService;

    private ImportService importService;

    @BeforeEach
    void setUp() {
        FormulaInjectionSanitizer sanitizer = new FormulaInjectionSanitizer();
        ObjectMapper objectMapper = new ObjectMapper();
        importService = new ImportService(
                new ImportFileValidator(),
                new TrelloImportParser(objectMapper, sanitizer),
                new ImportSpreadsheetParser(sanitizer),
                sanitizer,
                objectMapper,
                projectRepository,
                projectMemberRepository,
                userRepository,
                boardColumnRepository,
                taskRepository,
                subtaskRepository,
                projectAccessGuard,
                activityLogServiceProvider
        );
    }

    @Test
    void previewAndCommitCreatesColumnsTasksSubtasksInSingleTransactionalMethod() throws NoSuchMethodException {
        Method commitMethod = ImportService.class.getMethod("commitImport", UUID.class, ImportCommitRequest.class);
        assertThat(commitMethod.isAnnotationPresent(Transactional.class)).isTrue();

        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID existingTodoId = UUID.randomUUID();

        ProjectMember ownerMember = member(projectId, ownerId, ProjectRole.OWNER);
        when(projectAccessGuard.requireOwner(projectId)).thenReturn(ownerMember);
        when(projectRepository.existsById(projectId)).thenReturn(true);

        Project project = new Project();
        project.setId(projectId);
        project.setKeyPrefix("KC");
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        BoardColumn existingTodo = column(projectId, existingTodoId, "To Do", 0, false);
        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(existingTodo));

        User ownerUser = new User();
        ownerUser.setId(ownerId);
        ownerUser.setUsername("dinhthanh");
        ownerUser.setFullName("Thanh");
        ownerUser.setEmail("thanh@kancrew.vn");
        ownerUser.setSystemRole(SystemRole.STANDARD_USER);
        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId)).thenReturn(List.of(ownerMember));
        when(userRepository.findAllById(any())).thenReturn(List.of(ownerUser));

        String csv = "Title,Column,Priority,Assignee\nTask 1,To Do,HIGH,@dinhthanh\nTask 2,Done,LOW,\n";
        MockMultipartFile file = new MockMultipartFile("file", "board.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        ImportPreviewResponse preview = importService.previewImport(projectId, file, ImportSourceType.CSV, null);
        assertThat(preview.validRows()).isEqualTo(2);
        assertThat(preview.columns()).hasSize(2);

        when(boardColumnRepository.save(any(BoardColumn.class))).thenAnswer(inv -> {
            BoardColumn c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });
        when(taskRepository.findByProjectIdOrderByColumnIdAscPositionAsc(projectId)).thenReturn(List.of());
        when(taskRepository.findTaskKeysByProjectId(projectId)).thenReturn(List.of("KC-03"));
        when(taskRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<Task> tasks = inv.getArgument(0);
            for (Task t : tasks) {
                t.setId(UUID.randomUUID());
            }
            return tasks;
        });
        when(subtaskRepository.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));
        when(activityLogServiceProvider.getIfAvailable()).thenReturn(activityLogService);

        ImportCommitResponse committed = importService.commitImport(
                projectId,
                new ImportCommitRequest(
                        ImportSourceType.TRELLO_JSON,
                        List.of(new CommitColumnItem("Done", null, true)),
                        List.of(
                                new CommitTaskItem(
                                        "=Task 1",
                                        "to do",
                                        "=desc",
                                        TaskPriority.HIGH,
                                        Instant.parse("2026-12-30T00:00:00Z"),
                                        BigDecimal.valueOf(3.0),
                                        "@dinhthanh",
                                        List.of(new ImportSubtaskItem("Sub A", true))
                                ),
                                new CommitTaskItem(
                                        "Task 2",
                                        "Done",
                                        null,
                                        TaskPriority.LOW,
                                        null,
                                        null,
                                        null,
                                        List.of()
                                )
                        )
                )
        );

        assertThat(committed.columnsCreated()).isEqualTo(1);
        assertThat(committed.tasksCreated()).isEqualTo(2);
        assertThat(committed.subtasksCreated()).isEqualTo(1);
        assertThat(committed.createdTaskKeys()).containsExactly("KC-04", "KC-05");
        assertThat(committed.tasks().get(0).title()).isEqualTo("Task 1");
        assertThat(committed.tasks().get(0).description()).isEqualTo("desc");
        assertThat(committed.tasks().get(0).completedAt()).isNull();
        assertThat(committed.tasks().get(1).completedAt()).isNotNull();
        verify(activityLogService).record(eq(projectId), eq(null), eq(ownerId), eq(ActivityActorType.USER), eq("BOARD_IMPORTED"), any());
    }

    @Test
    void commitImportRejectsNonMemberAssigneeBeforePersistingTasks() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        ProjectMember ownerMember = member(projectId, ownerId, ProjectRole.OWNER);

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(ownerMember);
        Project project = new Project();
        project.setId(projectId);
        project.setKeyPrefix("KC");
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId))
                .thenReturn(List.of(column(projectId, UUID.randomUUID(), "Backlog", 0, false)));
        when(projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId)).thenReturn(List.of(ownerMember));
        when(userRepository.findAllById(any())).thenReturn(List.of());

        assertThatThrownBy(() -> importService.commitImport(
                projectId,
                new ImportCommitRequest(
                        ImportSourceType.CSV,
                        List.of(),
                        List.of(new CommitTaskItem("Task X", "Backlog", null, TaskPriority.MEDIUM, null, null, "outsider", List.of()))
                )
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_ASSIGNEE"));

        verify(taskRepository, never()).saveAll(anyList());
        verify(subtaskRepository, never()).saveAll(anyList());
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }

    private BoardColumn column(UUID projectId, UUID colId, String name, int pos, boolean done) {
        BoardColumn col = new BoardColumn();
        col.setId(colId);
        col.setProjectId(projectId);
        col.setName(name);
        col.setPosition(pos);
        col.setDoneColumn(done);
        return col;
    }
}
