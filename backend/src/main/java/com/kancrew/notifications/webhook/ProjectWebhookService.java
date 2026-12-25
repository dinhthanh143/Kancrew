package com.kancrew.notifications.webhook;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.notifications.webhook.dto.CreateWebhookRequest;
import com.kancrew.notifications.webhook.dto.UpdateWebhookRequest;
import com.kancrew.notifications.webhook.dto.WebhookDeliveryLogResponse;
import com.kancrew.notifications.webhook.dto.WebhookResponse;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectRepository;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ProjectWebhookService {

    private final ProjectWebhookRepository webhookRepository;
    private final WebhookDeliveryLogRepository deliveryLogRepository;
    private final ProjectRepository projectRepository;
    private final ProjectAccessGuard projectAccessGuard;
    private final WebhookUrlValidator urlValidator;
    private final WebhookSigningService signingService;
    private final WebhookDeliveryService deliveryService;
    private final SecurityAuditService securityAuditService;

    public ProjectWebhookService(
            ProjectWebhookRepository webhookRepository,
            WebhookDeliveryLogRepository deliveryLogRepository,
            ProjectRepository projectRepository,
            ProjectAccessGuard projectAccessGuard,
            WebhookUrlValidator urlValidator,
            WebhookSigningService signingService,
            WebhookDeliveryService deliveryService,
            SecurityAuditService securityAuditService
    ) {
        this.webhookRepository = webhookRepository;
        this.deliveryLogRepository = deliveryLogRepository;
        this.projectRepository = projectRepository;
        this.projectAccessGuard = projectAccessGuard;
        this.urlValidator = urlValidator;
        this.signingService = signingService;
        this.deliveryService = deliveryService;
        this.securityAuditService = securityAuditService;
    }

    @Transactional(readOnly = true)
    public List<WebhookResponse> listWebhooks(UUID projectId) {
        projectAccessGuard.requireOwner(projectId);
        return webhookRepository.findByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(WebhookResponse::from)
                .toList();
    }

    @Transactional
    public WebhookResponse createWebhook(UUID projectId, UUID actorUserId, CreateWebhookRequest request) {
        projectAccessGuard.requireOwner(projectId);
        requireProject(projectId);

        String safeUrl = urlValidator.validateUrlOrThrow(request.webhookUrl(), "webhookUrl");
        List<String> validEvents = normalizeEventsOrThrow(request.events());

        ProjectWebhook entity = new ProjectWebhook();
        entity.setProjectId(projectId);
        entity.setName(request.name().trim());
        entity.setProvider(request.provider());
        entity.setWebhookUrl(safeUrl);
        entity.setEvents(validEvents);
        entity.setActive(request.active() == null || request.active());
        entity.setSigningSecretEncrypted(signingService.encryptSecretIfPresent(request.signingSecret()));

        ProjectWebhook saved = webhookRepository.save(entity);
        securityAuditService.record(
                actorUserId,
                "PROJECT_WEBHOOK_CREATED",
                "PROJECT_WEBHOOK",
                saved.getId().toString(),
                Map.of("projectId", projectId.toString(), "provider", saved.getProvider().name()),
                null
        );
        return WebhookResponse.from(saved);
    }

    @Transactional
    public WebhookResponse updateWebhook(UUID projectId, UUID webhookId, UpdateWebhookRequest request) {
        projectAccessGuard.requireOwner(projectId);
        ProjectWebhook webhook = findWebhookOrThrow(projectId, webhookId);

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException(
                        "INVALID_WEBHOOK_NAME",
                        "Webhook name must not be blank",
                        List.of(new FieldErrorDetail("name", "Webhook name must not be blank"))
                );
            }
            webhook.setName(trimmed);
        }
        if (request.provider() != null) {
            webhook.setProvider(request.provider());
        }
        if (request.webhookUrl() != null) {
            webhook.setWebhookUrl(urlValidator.validateUrlOrThrow(request.webhookUrl(), "webhookUrl"));
        }
        if (request.events() != null) {
            webhook.setEvents(normalizeEventsOrThrow(request.events()));
        }
        if (request.active() != null) {
            webhook.setActive(request.active());
        }
        if (Boolean.TRUE.equals(request.clearSigningSecret())) {
            webhook.setSigningSecretEncrypted(null);
        } else if (request.signingSecret() != null && !request.signingSecret().isBlank()) {
            webhook.setSigningSecretEncrypted(signingService.encryptSecretIfPresent(request.signingSecret()));
        }

        ProjectWebhook saved = webhookRepository.save(webhook);
        return WebhookResponse.from(saved);
    }

    @Transactional
    public void deleteWebhook(UUID projectId, UUID actorUserId, UUID webhookId) {
        projectAccessGuard.requireOwner(projectId);
        ProjectWebhook webhook = findWebhookOrThrow(projectId, webhookId);
        webhookRepository.delete(webhook);
        securityAuditService.record(
                actorUserId,
                "PROJECT_WEBHOOK_DELETED",
                "PROJECT_WEBHOOK",
                webhookId.toString(),
                Map.of("projectId", projectId.toString(), "provider", webhook.getProvider().name()),
                null
        );
    }

    @Transactional(readOnly = true)
    public List<WebhookDeliveryLogResponse> listDeliveryLogs(UUID projectId, UUID webhookId) {
        projectAccessGuard.requireOwner(projectId);
        List<WebhookDeliveryLog> logs = webhookId != null
                ? deliveryLogRepository.findTop20ByWebhookIdAndProjectIdOrderByCreatedAtDesc(webhookId, projectId)
                : deliveryLogRepository.findTop30ByProjectIdOrderByCreatedAtDesc(projectId);
        return logs.stream().map(WebhookDeliveryLogResponse::from).toList();
    }

    @Transactional
    public WebhookDeliveryLogResponse testWebhook(UUID projectId, UUID webhookId) {
        projectAccessGuard.requireOwner(projectId);
        Project project = requireProject(projectId);
        ProjectWebhook webhook = findWebhookOrThrow(projectId, webhookId);

        WebhookDeliveryLog deliveryLog = deliveryService.deliverTest(webhook, project.getName());
        return WebhookDeliveryLogResponse.from(deliveryLog);
    }

    private Project requireProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));
    }

    private ProjectWebhook findWebhookOrThrow(UUID projectId, UUID webhookId) {
        return webhookRepository.findByIdAndProjectId(webhookId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("WEBHOOK_NOT_FOUND", "Webhook not found"));
    }

    private static List<String> normalizeEventsOrThrow(List<WebhookEventType> events) {
        if (events == null || events.isEmpty()) {
            throw new BadRequestException(
                    "INVALID_WEBHOOK_EVENTS",
                    "Select at least one webhook event",
                    List.of(new FieldErrorDetail("events", "Select at least one webhook event"))
            );
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (WebhookEventType eventType : events) {
            if (eventType == null || eventType == WebhookEventType.WEBHOOK_TEST) {
                throw new BadRequestException(
                        "INVALID_WEBHOOK_EVENTS",
                        "Unsupported subscription event type",
                        List.of(new FieldErrorDetail("events", "Unsupported subscription event type"))
                );
            }
            normalized.add(eventType.name());
        }
        return List.copyOf(normalized);
    }
}
