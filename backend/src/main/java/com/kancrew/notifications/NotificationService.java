package com.kancrew.notifications;

import com.kancrew.common.PageResponse;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.notifications.dto.NotificationFeedResponse;
import com.kancrew.notifications.dto.NotificationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public NotificationFeedResponse listForUser(UUID userId, Boolean unreadOnly, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
        PageRequest pageable = PageRequest.of(safePage, safeSize);

        Page<AppNotification> result = Boolean.TRUE.equals(unreadOnly)
                ? notificationRepository.findByUserIdAndReadOrderByCreatedAtDesc(userId, false, pageable)
                : notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);

        long unreadCount = notificationRepository.countByUserIdAndReadFalse(userId);
        return new NotificationFeedResponse(PageResponse.from(result, NotificationResponse::from), unreadCount);
    }

    @Transactional
    public NotificationResponse markAsRead(UUID userId, UUID notificationId) {
        AppNotification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found"));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return NotificationResponse.from(notification);
    }

    @Transactional
    public int markAllAsRead(UUID userId) {
        return notificationRepository.markAllAsReadByUserId(userId);
    }

    @Transactional
    public AppNotification createNotification(
            UUID userId,
            String type,
            String title,
            String body,
            String link
    ) {
        AppNotification notification = new AppNotification();
        notification.setUserId(userId);
        notification.setType(truncate(type, 40));
        notification.setTitle(truncate(title, 180));
        notification.setBody(body != null ? body.trim() : "");
        notification.setLink(sanitizeInternalLink(link));
        notification.setRead(false);
        return notificationRepository.save(notification);
    }

    static String sanitizeInternalLink(String rawLink) {
        if (rawLink == null || rawLink.isBlank()) {
            return null;
        }
        String trimmed = rawLink.trim();
        if (!trimmed.startsWith("/") || trimmed.startsWith("//")) {
            return "/workspace";
        }
        return truncate(trimmed, 255);
    }

    private static String truncate(String val, int maxLen) {
        if (val == null) return "";
        String t = val.trim();
        return t.length() <= maxLen ? t : t.substring(0, maxLen);
    }
}
