package com.kancrew.notifications;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.PageResponse;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.config.SecurityConfig;
import com.kancrew.notifications.dto.NotificationFeedResponse;
import com.kancrew.notifications.dto.NotificationResponse;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = NotificationController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class NotificationControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private NotificationService notificationService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void servesAuthenticatedUserNotificationsSupportsReadAndPreventsIdor() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        UUID foreignNotifId = UUID.randomUUID();
        String token = bearerToken(userId, "dinhthanh");

        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized());

        NotificationResponse item = new NotificationResponse(
                notifId, "COMMENT_MENTION", "Nhắc tên", "Nội dung", "/projects/1/board", false, Instant.now()
        );
        when(notificationService.listForUser(userId, true, 0, 15)).thenReturn(
                new NotificationFeedResponse(
                        new PageResponse<>(List.of(item), 0, 15, 1, 1, true, true, false, false),
                        1L
                )
        );

        mockMvc.perform(get("/api/v1/notifications")
                        .param("unreadOnly", "true")
                        .param("page", "0")
                        .param("size", "15")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.notifications.content[0].isRead").value(false));

        when(notificationService.markAsRead(userId, notifId)).thenReturn(
                new NotificationResponse(notifId, "COMMENT_MENTION", "Nhắc tên", "Nội dung", "/projects/1/board", true, Instant.now())
        );
        mockMvc.perform(patch("/api/v1/notifications/{id}/read", notifId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead").value(true));

        when(notificationService.markAsRead(userId, foreignNotifId))
                .thenThrow(new ResourceNotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found"));
        mockMvc.perform(patch("/api/v1/notifications/{id}/read", foreignNotifId)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOTIFICATION_NOT_FOUND"));

        when(notificationService.markAllAsRead(userId)).thenReturn(4);
        mockMvc.perform(patch("/api/v1/notifications/read-all")
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.markedCount").value(4));
    }

    private String bearerToken(UUID userId, String username) {
        User u = new User();
        u.setId(userId);
        u.setUsername(username);
        u.setEmail(username + "@kancrew.vn");
        u.setSystemRole(SystemRole.STANDARD_USER);
        return "Bearer " + jwtService.issueAccessToken(u);
    }
}
