package com.kancrew.notifications.webhook.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kancrew.notifications.webhook.ProjectWebhook;
import com.kancrew.notifications.webhook.WebhookProvider;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WebhookResponse(
        UUID id,
        UUID projectId,
        String name,
        WebhookProvider provider,
        String webhookUrl,
        List<String> events,
        @JsonProperty("isActive") boolean active,
        boolean hasCustomSecret,
        Instant createdAt,
        Instant updatedAt
) {
    public static WebhookResponse from(ProjectWebhook webhook) {
        return new WebhookResponse(
                webhook.getId(),
                webhook.getProjectId(),
                webhook.getName(),
                webhook.getProvider(),
                webhook.getWebhookUrl(),
                webhook.getEvents() == null ? List.of() : List.copyOf(webhook.getEvents()),
                webhook.isActive(),
                webhook.getSigningSecretEncrypted() != null && !webhook.getSigningSecretEncrypted().isBlank(),
                webhook.getCreatedAt(),
                webhook.getUpdatedAt()
        );
    }
}
