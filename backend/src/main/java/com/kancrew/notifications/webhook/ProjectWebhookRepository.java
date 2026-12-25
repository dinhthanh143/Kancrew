package com.kancrew.notifications.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectWebhookRepository extends JpaRepository<ProjectWebhook, UUID> {

    List<ProjectWebhook> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<ProjectWebhook> findByIdAndProjectId(UUID id, UUID projectId);

    List<ProjectWebhook> findByProjectIdAndActiveTrue(UUID projectId);
}
