package com.kancrew.notifications.webhook.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kancrew.notifications.webhook.WebhookDeliveryLog;
import com.kancrew.notifications.webhook.WebhookDeliveryStatus;

import java.time.Instant;
import java.util.UUID;

public record WebhookDeliveryLogResponse(
        UUID id,
        UUID webhookId,
        UUID projectId,
        String eventType,
        Integer httpStatus,
        String responseSnippet,
        int attemptCount,
        int latencyMs,
        WebhookDeliveryStatus status,
        @JsonProperty("isTest") boolean test,
        String errorMessage,
        Instant deliveredAt,
        Instant createdAt
) {
    public static WebhookDeliveryLogResponse from(WebhookDeliveryLog log) {
        return new WebhookDeliveryLogResponse(
                log.getId(),
                log.getWebhookId(),
                log.getProjectId(),
                log.getEventType(),
                log.getHttpStatus(),
                log.getResponseSnippet(),
                log.getAttemptCount(),
                log.getLatencyMs(),
                log.getStatus(),
                log.isTest(),
                log.getErrorMessage(),
                log.getDeliveredAt(),
                log.getCreatedAt()
        );
    }
}
