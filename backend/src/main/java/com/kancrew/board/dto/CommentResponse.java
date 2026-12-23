package com.kancrew.board.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CommentResponse(
        UUID id,
        UUID taskId,
        UUID authorId,
        String authorUsername,
        String authorFullName,
        String content,
        List<String> mentionedUsernames,
        Instant createdAt
) {
}
