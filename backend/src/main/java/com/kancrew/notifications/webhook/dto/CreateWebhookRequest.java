package com.kancrew.notifications.webhook.dto;

import com.kancrew.notifications.webhook.WebhookEventType;
import com.kancrew.notifications.webhook.WebhookProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateWebhookRequest(
        @NotBlank(message = "Webhook name is required")
        @Size(max = 100, message = "Webhook name must be at most 100 characters")
        String name,

        @NotNull(message = "Webhook provider is required")
        WebhookProvider provider,

        @NotBlank(message = "Webhook URL is required")
        @Size(max = 500, message = "Webhook URL must be at most 500 characters")
        String webhookUrl,

        @NotEmpty(message = "Select at least one webhook event")
        List<@NotNull WebhookEventType> events,

        @Size(max = 128, message = "Signing secret must be at most 128 characters")
        String signingSecret,

        Boolean active
) {
}
