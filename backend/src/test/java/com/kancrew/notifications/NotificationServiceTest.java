package com.kancrew.notifications;

import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.notifications.dto.NotificationFeedResponse;
import com.kancrew.notifications.dto.NotificationResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock private NotificationRepository notificationRepository;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notificationRepository);
    }

    @Test
    void listsUnreadAndAllWithPaginationAndAntiIdorOwnership() {
        UUID userId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();

        AppNotification n = new AppNotification();
        n.setId(notifId);
        n.setUserId(userId);
        n.setType("COMMENT_MENTION");
        n.setTitle("@hoangnam nhắc bạn");
        n.setBody("Kiểm tra task KC-04");
        n.setLink("/projects/p1/board");
        n.setRead(false);

        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(eq(userId), eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(n), PageRequest.of(0, 20), 1));
        when(notificationRepository.countByUserIdAndReadFalse(userId)).thenReturn(1L);

        NotificationFeedResponse feed = service.listForUser(userId, false, -2, 20);
        assertThat(feed.unreadCount()).isEqualTo(1L);
        assertThat(feed.notifications().content()).hasSize(1);
        assertThat(feed.notifications().content().get(0).isRead()).isFalse();

        when(notificationRepository.findByUserIdAndReadOrderByCreatedAtDesc(eq(userId), eq(false), eq(PageRequest.of(0, 50))))
                .thenReturn(new PageImpl<>(List.of(n), PageRequest.of(0, 50), 1));
        NotificationFeedResponse unreadFeed = service.listForUser(userId, true, 0, 500);
        assertThat(unreadFeed.notifications().size()).isEqualTo(50);

        when(notificationRepository.findByIdAndUserId(notifId, userId)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any(AppNotification.class))).thenAnswer(inv -> inv.getArgument(0));
        NotificationResponse read = service.markAsRead(userId, notifId);
        assertThat(read.isRead()).isTrue();

        // Anti-IDOR: accessing another user's notification fails with 404
        UUID otherUser = UUID.randomUUID();
        when(notificationRepository.findByIdAndUserId(notifId, otherUser)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.markAsRead(otherUser, notifId))
                .isInstanceOf(ResourceNotFoundException.class);

        when(notificationRepository.markAllAsReadByUserId(userId)).thenReturn(3);
        assertThat(service.markAllAsRead(userId)).isEqualTo(3);
        verify(notificationRepository).markAllAsReadByUserId(userId);
    }

    @Test
    void sanitizesUnsafeExternalLinksOnCreation() {
        when(notificationRepository.save(any(AppNotification.class))).thenAnswer(inv -> inv.getArgument(0));

        AppNotification safe = service.createNotification(
                UUID.randomUUID(), "MENTION", "Title", "Body", "https://evil.example/phish"
        );
        assertThat(safe.getLink()).isEqualTo("/workspace");

        AppNotification protocolRelative = service.createNotification(
                UUID.randomUUID(), "MENTION", "Title", "Body", "//evil.example"
        );
        assertThat(protocolRelative.getLink()).isEqualTo("/workspace");

        AppNotification valid = service.createNotification(
                UUID.randomUUID(), "MENTION", "Title", "Body", "/projects/123/board"
        );
        assertThat(valid.getLink()).isEqualTo("/projects/123/board");
    }
}
