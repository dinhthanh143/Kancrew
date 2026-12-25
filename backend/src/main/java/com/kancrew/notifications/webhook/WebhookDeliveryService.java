package com.kancrew.notifications.webhook;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.config.WebhookProperties;
import com.kancrew.notifications.webhook.WebhookTransportClient.HttpDeliveryOutcome;
import com.kancrew.notifications.webhook.WebhookUrlValidator.SsrfCheckResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
public class WebhookDeliveryService {

    @FunctionalInterface
    interface BackoffSleeper {
        void sleepMillis(long ms) throws InterruptedException;
    }

    private final ProjectWebhookRepository webhookRepository;
    private final WebhookDeliveryLogRepository deliveryLogRepository;
    private final WebhookUrlValidator urlValidator;
    private final WebhookSigningService signingService;
    private final WebhookPayloadFormatter payloadFormatter;
    private final WebhookTransportClient transportClient;
    private final WebhookProperties webhookProperties;
    private final ObjectMapper objectMapper;
    private final BackoffSleeper sleeper;

    @Autowired
    public WebhookDeliveryService(
            ProjectWebhookRepository webhookRepository,
            WebhookDeliveryLogRepository deliveryLogRepository,
            WebhookUrlValidator urlValidator,
            WebhookSigningService signingService,
            WebhookPayloadFormatter payloadFormatter,
            WebhookTransportClient transportClient,
            WebhookProperties webhookProperties,
            ObjectMapper objectMapper
    ) {
        this(
                webhookRepository,
                deliveryLogRepository,
                urlValidator,
                signingService,
                payloadFormatter,
                transportClient,
                webhookProperties,
                objectMapper,
                Thread::sleep
        );
    }

    WebhookDeliveryService(
            ProjectWebhookRepository webhookRepository,
            WebhookDeliveryLogRepository deliveryLogRepository,
            WebhookUrlValidator urlValidator,
            WebhookSigningService signingService,
            WebhookPayloadFormatter payloadFormatter,
            WebhookTransportClient transportClient,
            WebhookProperties webhookProperties,
            ObjectMapper objectMapper,
            BackoffSleeper sleeper
    ) {
        this.webhookRepository = webhookRepository;
        this.deliveryLogRepository = deliveryLogRepository;
        this.urlValidator = urlValidator;
        this.signingService = signingService;
        this.payloadFormatter = payloadFormatter;
        this.transportClient = transportClient;
        this.webhookProperties = webhookProperties;
        this.objectMapper = objectMapper;
        this.sleeper = sleeper;
    }

    public boolean hasActiveSubscription(UUID projectId, WebhookEventType eventType) {
        return webhookRepository.findByProjectIdAndActiveTrue(projectId).stream()
                .anyMatch(w -> isSubscribedTo(w, eventType));
    }

    @Transactional
    public void dispatchEvent(
            UUID projectId,
            String projectName,
            WebhookEventType eventType,
            String summaryText,
            Map<String, Object> data
    ) {
        if (projectId == null || eventType == null || eventType == WebhookEventType.WEBHOOK_TEST) {
            return;
        }
        List<ProjectWebhook> activeWebhooks = webhookRepository.findByProjectIdAndActiveTrue(projectId);
        for (ProjectWebhook webhook : activeWebhooks) {
            if (!isSubscribedTo(webhook, eventType)) {
                continue;
            }
            try {
                deliverInternal(webhook, projectName, eventType, summaryText, data, false);
            } catch (Exception ex) {
                log.warn("Webhook dispatch error webhookId={} event={} reason={}",
                        webhook.getId(), eventType, ex.getMessage());
            }
        }
    }

    @Transactional
    public WebhookDeliveryLog deliverTest(ProjectWebhook webhook, String projectName) {
        Map<String, Object> sampleData = Map.of(
                "test", true,
                "webhookName", webhook.getName(),
                "provider", webhook.getProvider().name(),
                "message", "Đây là sự kiện kiểm thử từ Kancrew Outgoing Webhook."
        );
        String summary = "[Kancrew Test] Kết nối webhook '" + webhook.getName() + "' cho dự án " + projectName + " thành công!";
        return deliverInternal(webhook, projectName, WebhookEventType.WEBHOOK_TEST, summary, sampleData, true);
    }

    private WebhookDeliveryLog deliverInternal(
            ProjectWebhook webhook,
            String projectName,
            WebhookEventType eventType,
            String summaryText,
            Map<String, Object> data,
            boolean isTest
    ) {
        Map<String, Object> payloadMap = payloadFormatter.formatPayload(
                webhook.getProvider(),
                eventType,
                webhook.getProjectId(),
                projectName,
                summaryText,
                data
        );

        String rawJson = serializePayload(payloadMap);
        WebhookDeliveryLog logEntry = new WebhookDeliveryLog();
        logEntry.setWebhookId(webhook.getId());
        logEntry.setProjectId(webhook.getProjectId());
        logEntry.setEventType(eventType.name());
        logEntry.setPayloadJson(payloadMap);
        logEntry.setTest(isTest);

        SsrfCheckResult ssrfCheck = urlValidator.checkUrlSafety(webhook.getWebhookUrl());
        if (!ssrfCheck.allowed()) {
            logEntry.setAttemptCount(1);
            logEntry.setLatencyMs(0);
            logEntry.setStatus(WebhookDeliveryStatus.BLOCKED_SSRF);
            logEntry.setErrorMessage(truncate(ssrfCheck.errorMessage(), 500));
            return deliveryLogRepository.save(logEntry);
        }

        String secret = signingService.resolveSigningSecret(webhook);
        int maxAttempts = 1 + Math.max(0, webhookProperties.getMaxRetries());
        String deliveryId = UUID.randomUUID().toString();

        long startNanos = System.nanoTime();
        Integer lastStatus = null;
        String lastSnippet = null;
        String lastError = null;
        int attemptsUsed = 0;
        boolean delivered = false;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            attemptsUsed = attempt;
            long ts = Instant.now().getEpochSecond();
            String sigHeader = signingService.buildSignatureHeader(secret, ts, rawJson);
            Map<String, String> headers = Map.of(
                    "X-Kancrew-Signature", sigHeader,
                    "X-Kancrew-Event", eventType.name(),
                    "X-Kancrew-Delivery", deliveryId,
                    "X-Kancrew-Attempt", String.valueOf(attempt)
            );

            try {
                HttpDeliveryOutcome outcome = transportClient.postJson(ssrfCheck.normalizedUrl(), rawJson, headers);
                lastStatus = outcome.statusCode();
                lastSnippet = truncate(outcome.responseBody(), 500);

                if (lastStatus >= 200 && lastStatus < 300) {
                    delivered = true;
                    lastError = null;
                    break;
                }

                lastError = "HTTP " + lastStatus;
                // Do not retry client configuration/auth 4xx errors
                if (lastStatus >= 400 && lastStatus < 500) {
                    break;
                }
            } catch (Exception ex) {
                lastError = truncate(ex.getClass().getSimpleName() + ": " + ex.getMessage(), 500);
            }

            if (attempt < maxAttempts) {
                long backoffMs = 250L * (1L << (attempt - 1));
                try {
                    sleeper.sleepMillis(backoffMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    lastError = "Interrupted during webhook retry backoff";
                    break;
                }
            }
        }

        int latencyMs = (int) Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
        logEntry.setAttemptCount(attemptsUsed);
        logEntry.setLatencyMs(latencyMs);
        logEntry.setHttpStatus(lastStatus);
        logEntry.setResponseSnippet(lastSnippet);
        logEntry.setErrorMessage(truncate(lastError, 500));
        if (delivered) {
            logEntry.setStatus(WebhookDeliveryStatus.SUCCESS);
            logEntry.setDeliveredAt(Instant.now());
        } else {
            logEntry.setStatus(WebhookDeliveryStatus.FAILED);
        }

        return deliveryLogRepository.save(logEntry);
    }

    private boolean isSubscribedTo(ProjectWebhook webhook, WebhookEventType eventType) {
        return webhook.getEvents() != null && webhook.getEvents().contains(eventType.name());
    }

    private String serializePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize webhook JSON payload", ex);
        }
    }

    private static String truncate(String val, int maxLen) {
        if (val == null) return null;
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
