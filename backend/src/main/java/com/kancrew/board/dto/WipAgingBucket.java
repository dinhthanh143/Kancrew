package com.kancrew.board.dto;

public record WipAgingBucket(
        String bucket,
        String label,
        int count,
        double percentage
) {
}
