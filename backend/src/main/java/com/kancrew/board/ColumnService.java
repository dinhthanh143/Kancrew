package com.kancrew.board;

import com.kancrew.board.dto.ColumnResponse;
import com.kancrew.board.dto.CreateColumnRequest;
import com.kancrew.board.dto.ReorderColumnsRequest;
import com.kancrew.board.dto.UpdateColumnRequest;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ColumnService {

    private final BoardColumnRepository boardColumnRepository;
    private final ProjectAccessGuard projectAccessGuard;

    public ColumnService(
            BoardColumnRepository boardColumnRepository,
            ProjectAccessGuard projectAccessGuard
    ) {
        this.boardColumnRepository = boardColumnRepository;
        this.projectAccessGuard = projectAccessGuard;
    }

    @Transactional(readOnly = true)
    public List<ColumnResponse> listColumns(UUID projectId) {
        projectAccessGuard.requireMembership(projectId);
        return boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId).stream()
                .map(ColumnResponse::from)
                .toList();
    }

    @Transactional
    public ColumnResponse createColumn(UUID projectId, CreateColumnRequest request) {
        projectAccessGuard.requireOwner(projectId);
        String name = normalizeAndValidateName(request.name());
        validateWipLimit(request.wipLimit());

        List<BoardColumn> existing = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        int nextPosition = existing.isEmpty()
                ? 0
                : existing.get(existing.size() - 1).getPosition() + 1;

        BoardColumn column = new BoardColumn();
        column.setProjectId(projectId);
        column.setName(name);
        column.setPosition(nextPosition);
        column.setWipLimit(request.wipLimit());
        column.setDoneColumn(Boolean.TRUE.equals(request.isDoneColumn()));

        return ColumnResponse.from(boardColumnRepository.save(column));
    }

    @Transactional
    public ColumnResponse updateColumn(UUID projectId, UUID columnId, UpdateColumnRequest request) {
        projectAccessGuard.requireOwner(projectId);
        BoardColumn column = findColumnOrThrow(projectId, columnId);

        if (request.name() != null) {
            column.setName(normalizeAndValidateName(request.name()));
        }
        if (Boolean.TRUE.equals(request.clearWipLimit())) {
            column.setWipLimit(null);
        } else if (request.wipLimit() != null) {
            validateWipLimit(request.wipLimit());
            column.setWipLimit(request.wipLimit());
        }
        if (request.isDoneColumn() != null) {
            column.setDoneColumn(request.isDoneColumn());
        }

        return ColumnResponse.from(boardColumnRepository.save(column));
    }

    @Transactional
    public List<ColumnResponse> reorderColumns(UUID projectId, ReorderColumnsRequest request) {
        projectAccessGuard.requireOwner(projectId);
        List<BoardColumn> existing = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        List<UUID> requestedIds = request.columnIds();

        Set<UUID> uniqueRequested = new HashSet<>(requestedIds);
        if (requestedIds.size() != existing.size() || uniqueRequested.size() != existing.size()) {
            throw new BadRequestException(
                    "INVALID_COLUMN_REORDER",
                    "Column order must contain all columns of this project exactly once"
            );
        }

        Map<UUID, BoardColumn> byId = existing.stream()
                .collect(Collectors.toMap(BoardColumn::getId, Function.identity()));
        if (!byId.keySet().equals(uniqueRequested)) {
            throw new BadRequestException(
                    "INVALID_COLUMN_REORDER",
                    "Column order contains columns that do not belong to this project"
            );
        }

        List<BoardColumn> reordered = new ArrayList<>(existing.size());
        for (int i = 0; i < requestedIds.size(); i++) {
            BoardColumn col = byId.get(requestedIds.get(i));
            col.setPosition(i);
            reordered.add(col);
        }

        return boardColumnRepository.saveAll(reordered).stream()
                .map(ColumnResponse::from)
                .toList();
    }

    @Transactional
    public void deleteColumn(UUID projectId, UUID columnId) {
        projectAccessGuard.requireOwner(projectId);
        List<BoardColumn> existing = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        if (existing.size() <= 1) {
            throw new ConflictException(
                    "CANNOT_DELETE_LAST_COLUMN",
                    "Cannot delete the last column of the project"
            );
        }

        BoardColumn target = findColumnOrThrow(projectId, columnId);
        boardColumnRepository.delete(target);

        List<BoardColumn> remaining = boardColumnRepository.findByProjectIdOrderByPositionAsc(projectId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setPosition(i);
        }
        boardColumnRepository.saveAll(remaining);
    }

    private BoardColumn findColumnOrThrow(UUID projectId, UUID columnId) {
        return boardColumnRepository.findByIdAndProjectId(columnId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("COLUMN_NOT_FOUND", "Column not found"));
    }

    private String normalizeAndValidateName(String rawName) {
        String trimmed = rawName == null ? "" : rawName.trim();
        if (trimmed.isEmpty() || trimmed.length() > 80) {
            throw new BadRequestException("INVALID_COLUMN_NAME", "Column name must be between 1 and 80 characters");
        }
        return trimmed;
    }

    private void validateWipLimit(Integer wipLimit) {
        if (wipLimit != null && wipLimit <= 0) {
            throw new BadRequestException("INVALID_WIP_LIMIT", "WIP limit must be greater than 0");
        }
    }
}
