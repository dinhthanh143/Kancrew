package com.kancrew.notifications.dto;

import com.kancrew.common.PageResponse;

public record NotificationFeedResponse(
        PageResponse<NotificationResponse> notifications,
        long unreadCount
) {
}
