package com.kancrew.notifications.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WebhookDeliveryLogRepository extends JpaRepository<WebhookDeliveryLog, UUID> {

    List<WebhookDeliveryLog> findTop30ByProjectIdOrderByCreatedAtDesc(UUID projectId);

    List<WebhookDeliveryLog> findTop20ByWebhookIdAndProjectIdOrderByCreatedAtDesc(UUID webhookId, UUID projectId);
}
