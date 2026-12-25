package com.kancrew.notifications.webhook;

import com.kancrew.common.ApiResponse;
import com.kancrew.notifications.webhook.dto.CreateWebhookRequest;
import com.kancrew.notifications.webhook.dto.UpdateWebhookRequest;
import com.kancrew.notifications.webhook.dto.WebhookDeliveryLogResponse;
import com.kancrew.notifications.webhook.dto.WebhookResponse;
import com.kancrew.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/webhooks")
public class ProjectWebhookController {

    private final ProjectWebhookService webhookService;

    public ProjectWebhookController(ProjectWebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @GetMapping
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<List<WebhookResponse>>> listWebhooks(@PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(webhookService.listWebhooks(projectId)));
    }

    @PostMapping
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<WebhookResponse>> createWebhook(
            @PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CreateWebhookRequest request
    ) {
        WebhookResponse created = webhookService.createWebhook(projectId, principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PatchMapping("/{webhookId}")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<WebhookResponse>> updateWebhook(
            @PathVariable UUID projectId,
            @PathVariable UUID webhookId,
            @Valid @RequestBody UpdateWebhookRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(webhookService.updateWebhook(projectId, webhookId, request)));
    }

    @DeleteMapping("/{webhookId}")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<Void>> deleteWebhook(
            @PathVariable UUID projectId,
            @PathVariable UUID webhookId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        webhookService.deleteWebhook(projectId, principal.userId(), webhookId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Webhook deleted"));
    }

    @GetMapping("/deliveries")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<List<WebhookDeliveryLogResponse>>> listDeliveries(
            @PathVariable UUID projectId,
            @RequestParam(required = false) UUID webhookId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(webhookService.listDeliveryLogs(projectId, webhookId)));
    }

    @PostMapping("/{webhookId}/test")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<WebhookDeliveryLogResponse>> testWebhook(
            @PathVariable UUID projectId,
            @PathVariable UUID webhookId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(webhookService.testWebhook(projectId, webhookId)));
    }
}
