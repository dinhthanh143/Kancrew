package com.kancrew.notifications.webhook;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class WebhookPayloadFormatter {

    public Map<String, Object> formatPayload(
            WebhookProvider provider,
            WebhookEventType eventType,
            UUID projectId,
            String projectName,
            String summaryText,
            Map<String, Object> data
    ) {
        String safeProjectName = (projectName != null && !projectName.isBlank()) ? projectName : "Kancrew Project";
        String safeText = (summaryText != null && !summaryText.isBlank()) ? summaryText : eventType.name();
        Map<String, Object> safeData = data != null ? data : Map.of();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", eventType.name());
        payload.put("timestamp", Instant.now().toString());
        payload.put("project", Map.of("id", projectId.toString(), "name", safeProjectName));
        payload.put("data", safeData);

        switch (provider != null ? provider : WebhookProvider.GENERIC) {
            case ZALO_BOT -> payload.put("text", safeText);
            case ZALO_OA -> payload.put("message", Map.of("text", safeText));
            case N8N, GENERIC -> payload.put("summary", safeText);
        }
        return payload;
    }
}
