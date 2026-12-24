package com.kancrew.notifications;

import com.kancrew.common.ApiResponse;
import com.kancrew.notifications.dto.NotificationFeedResponse;
import com.kancrew.notifications.dto.NotificationResponse;
import com.kancrew.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<NotificationFeedResponse>> listMyNotifications(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.listForUser(principal.userId(), unreadOnly, page, size)
        ));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markRead(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID notificationId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                notificationService.markAsRead(principal.userId(), notificationId)
        ));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllRead(
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        int markedCount = notificationService.markAllAsRead(principal.userId());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("markedCount", markedCount)));
    }
}
