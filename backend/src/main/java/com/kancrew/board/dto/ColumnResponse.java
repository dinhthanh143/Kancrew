package com.kancrew.board.dto;

import com.kancrew.board.BoardColumn;

import java.time.Instant;
import java.util.UUID;

public record ColumnResponse(
        UUID id,
        UUID projectId,
        String name,
        int position,
        Integer wipLimit,
        boolean isDoneColumn,
        Instant createdAt
) {
    public static ColumnResponse from(BoardColumn column) {
        return new ColumnResponse(
                column.getId(),
                column.getProjectId(),
                column.getName(),
                column.getPosition(),
                column.getWipLimit(),
                column.isDoneColumn(),
                column.getCreatedAt()
        );
    }
}
