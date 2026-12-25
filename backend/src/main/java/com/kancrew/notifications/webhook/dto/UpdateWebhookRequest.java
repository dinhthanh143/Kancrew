package com.kancrew.notifications.webhook.dto;

import com.kancrew.notifications.webhook.WebhookEventType;
import com.kancrew.notifications.webhook.WebhookProvider;
import jakarta.validation.constraints.Size;

import java.util.List;

public record UpdateWebhookRequest(
        @Size(min = 1, max = 100, message = "Webhook name must be 1-100 characters")
        String name,

        WebhookProvider provider,

        @Size(max = 500, message = "Webhook URL must be at most 500 characters")
        String webhookUrl,

        List<WebhookEventType> events,

        Boolean active,

        @Size(max = 128, message = "Signing secret must be at most 128 characters")
        String signingSecret,

        Boolean clearSigningSecret
) {
}
