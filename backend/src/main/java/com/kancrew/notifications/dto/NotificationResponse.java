package com.kancrew.notifications.dto;

import com.kancrew.notifications.AppNotification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String type,
        String title,
        String body,
        String link,
        boolean isRead,
        Instant createdAt
) {
    public static NotificationResponse from(AppNotification entity) {
        return new NotificationResponse(
                entity.getId(),
                entity.getType(),
                entity.getTitle(),
                entity.getBody(),
                entity.getLink(),
                entity.isRead(),
                entity.getCreatedAt()
        );
    }
}
