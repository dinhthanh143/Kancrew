package com.kancrew.admin.dto;

import com.kancrew.ai.AiFeature;
import com.kancrew.ai.AiUsageStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminAiUsageLogResponse(
        UUID id,
        UUID projectId,
        String projectName,
        UUID userId,
        String username,
        AiFeature feature,
        String model,
        int promptTokens,
        int completionTokens,
        BigDecimal estimatedCostUsd,
        int latencyMs,
        AiUsageStatus status,
        String errorCode,
        Instant createdAt
) {
}
