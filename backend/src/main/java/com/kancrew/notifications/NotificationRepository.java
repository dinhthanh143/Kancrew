package com.kancrew.notifications;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NotificationRepository extends JpaRepository<AppNotification, UUID> {
}
