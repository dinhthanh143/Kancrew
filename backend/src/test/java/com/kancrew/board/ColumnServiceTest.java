package com.kancrew.board;

import com.kancrew.board.dto.ColumnResponse;
import com.kancrew.board.dto.CreateColumnRequest;
import com.kancrew.board.dto.ReorderColumnsRequest;
import com.kancrew.board.dto.UpdateColumnRequest;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ColumnServiceTest {

    @Mock private BoardColumnRepository boardColumnRepository;
    @Mock private ProjectAccessGuard projectAccessGuard;

    private ColumnService columnService;

    @BeforeEach
    void setUp() {
        columnService = new ColumnService(boardColumnRepository, projectAccessGuard);
    }

    @Test
    void createColumnAppendsPositionAndValidatesWipLimit() {
        UUID projectId = UUID.randomUUID();
        when(projectAccessGuard.requireOwner(projectId)).thenReturn(member(projectId, ProjectRole.OWNER));

        BoardColumn c0 = col(projectId, UUID.randomUUID(), "Backlog", 0, null, false);
        BoardColumn c1 = col(projectId, UUID.randomUUID(), "To Do", 1, 5, false);
        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(c0, c1));
        when(boardColumnRepository.save(any(BoardColumn.class))).thenAnswer(inv -> {
            BoardColumn saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        ColumnResponse created = columnService.createColumn(
                projectId,
                new CreateColumnRequest("  QA Review ", 3, true)
        );

        assertThat(created.name()).isEqualTo("QA Review");
        assertThat(created.position()).isEqualTo(2);
        assertThat(created.wipLimit()).isEqualTo(3);
        assertThat(created.isDoneColumn()).isTrue();

        assertThatThrownBy(() -> columnService.createColumn(
                projectId,
                new CreateColumnRequest("Invalid WIP", 0, false)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_WIP_LIMIT"));
    }

    @Test
    void updateColumnSupportsClearingWipLimitAndBlocksCrossProjectAccess() {
        UUID projectId = UUID.randomUUID();
        UUID colId = UUID.randomUUID();
        UUID otherColId = UUID.randomUUID();

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(member(projectId, ProjectRole.OWNER));
        BoardColumn existing = col(projectId, colId, "Doing", 2, 3, false);
        when(boardColumnRepository.findByIdAndProjectId(colId, projectId)).thenReturn(Optional.of(existing));
        when(boardColumnRepository.findByIdAndProjectId(otherColId, projectId)).thenReturn(Optional.empty());
        when(boardColumnRepository.save(any(BoardColumn.class))).thenAnswer(inv -> inv.getArgument(0));

        ColumnResponse updated = columnService.updateColumn(
                projectId,
                colId,
                new UpdateColumnRequest("In Progress", null, true, false)
        );
        assertThat(updated.name()).isEqualTo("In Progress");
        assertThat(updated.wipLimit()).isNull();

        assertThatThrownBy(() -> columnService.updateColumn(
                projectId,
                otherColId,
                new UpdateColumnRequest("Foreign", null, null, null)
        ))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void reorderColumnsValidatesExactSetAndReindexesPositions() {
        UUID projectId = UUID.randomUUID();
        UUID id0 = UUID.randomUUID();
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(member(projectId, ProjectRole.OWNER));
        BoardColumn c0 = col(projectId, id0, "Backlog", 0, null, false);
        BoardColumn c1 = col(projectId, id1, "Doing", 1, 3, false);
        BoardColumn c2 = col(projectId, id2, "Done", 2, null, true);

        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId)).thenReturn(List.of(c0, c1, c2));
        when(boardColumnRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

        List<ColumnResponse> reordered = columnService.reorderColumns(
                projectId,
                new ReorderColumnsRequest(List.of(id2, id0, id1))
        );

        assertThat(reordered).extracting(ColumnResponse::id).containsExactly(id2, id0, id1);
        assertThat(reordered).extracting(ColumnResponse::position).containsExactly(0, 1, 2);

        // Missing or duplicate ID rejected cleanly
        assertThatThrownBy(() -> columnService.reorderColumns(
                projectId,
                new ReorderColumnsRequest(List.of(id0, id0, id1))
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_COLUMN_REORDER"));
    }

    @Test
    void deleteColumnReindexesRemainingAndPreventsDeletingLastColumn() {
        UUID projectId = UUID.randomUUID();
        UUID id0 = UUID.randomUUID();
        UUID id1 = UUID.randomUUID();

        when(projectAccessGuard.requireOwner(projectId)).thenReturn(member(projectId, ProjectRole.OWNER));

        BoardColumn c0 = col(projectId, id0, "To Do", 0, null, false);
        BoardColumn c1 = col(projectId, id1, "Done", 1, null, true);

        when(boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId))
                .thenReturn(List.of(c0, c1))
                .thenReturn(List.of(c1))
                .thenReturn(List.of(c1));
        when(boardColumnRepository.findByIdAndProjectId(id0, projectId)).thenReturn(Optional.of(c0));

        columnService.deleteColumn(projectId, id0);
        verify(boardColumnRepository).delete(c0);
        assertThat(c1.getPosition()).isEqualTo(0);

        // Attempt to delete the last remaining column -> 409 Conflict
        assertThatThrownBy(() -> columnService.deleteColumn(projectId, id1))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> assertThat(((ConflictException) ex).getCode()).isEqualTo("CANNOT_DELETE_LAST_COLUMN"));
    }

    private ProjectMember member(UUID projectId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(UUID.randomUUID());
        pm.setRole(role);
        return pm;
    }

    private BoardColumn col(
            UUID projectId,
            UUID colId,
            String name,
            int pos,
            Integer wip,
            boolean done
    ) {
        BoardColumn c = new BoardColumn();
        c.setId(colId);
        c.setProjectId(projectId);
        c.setName(name);
        c.setPosition(pos);
        c.setWipLimit(wip);
        c.setDoneColumn(done);
        return c;
    }
}
