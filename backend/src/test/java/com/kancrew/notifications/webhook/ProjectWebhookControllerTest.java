package com.kancrew.notifications.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.config.SecurityConfig;
import com.kancrew.notifications.webhook.dto.CreateWebhookRequest;
import com.kancrew.notifications.webhook.dto.WebhookDeliveryLogResponse;
import com.kancrew.notifications.webhook.dto.WebhookResponse;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ProjectWebhookController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class ProjectWebhookControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private ProjectWebhookService webhookService;
    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void enforcesOwnerOnlyRbacAndSupportsWebhookCrudAndTestEndpoint() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID webhookId = UUID.randomUUID();

        ProjectMember ownerMembership = new ProjectMember();
        ownerMembership.setProjectId(projectId);
        ownerMembership.setUserId(ownerId);
        ownerMembership.setRole(ProjectRole.OWNER);

        ProjectMember memberMembership = new ProjectMember();
        memberMembership.setProjectId(projectId);
        memberMembership.setUserId(memberId);
        memberMembership.setRole(ProjectRole.MEMBER);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerId)).thenReturn(Optional.of(ownerMembership));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberId)).thenReturn(Optional.of(memberMembership));

        String ownerToken = bearerToken(ownerId, "owner");
        String memberToken = bearerToken(memberId, "member");

        // MEMBER cannot list or create project webhooks -> 403 Forbidden
        mockMvc.perform(get("/api/v1/projects/" + projectId + "/webhooks")
                        .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isForbidden());

        // OWNER creates webhook
        WebhookResponse created = new WebhookResponse(
                webhookId,
                projectId,
                "Zalo Team",
                WebhookProvider.ZALO_BOT,
                "https://bot.zalo.example/hook",
                List.of("TASK_BLOCKED", "WEEKLY_REPORT_READY"),
                true,
                true,
                Instant.now(),
                Instant.now()
        );
        when(webhookService.createWebhook(eq(projectId), eq(ownerId), any(CreateWebhookRequest.class)))
                .thenReturn(created);

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/webhooks")
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWebhookRequest(
                                "Zalo Team",
                                WebhookProvider.ZALO_BOT,
                                "https://bot.zalo.example/hook",
                                List.of(WebhookEventType.TASK_BLOCKED, WebhookEventType.WEEKLY_REPORT_READY),
                                "secret-123",
                                true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(webhookId.toString()))
                .andExpect(jsonPath("$.data.isActive").value(true))
                .andExpect(jsonPath("$.data.hasCustomSecret").value(true));

        // SSRF error bubbles cleanly with 400 and fieldErrors
        when(webhookService.createWebhook(eq(projectId), eq(ownerId), any(CreateWebhookRequest.class)))
                .thenThrow(new BadRequestException(
                        "WEBHOOK_URL_BLOCKED",
                        "Webhook target resolves to a private, loopback, or restricted IP range",
                        List.of(new FieldErrorDetail("webhookUrl", "Blocked SSRF URL"))
                ));

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/webhooks")
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateWebhookRequest(
                                "SSRF",
                                WebhookProvider.GENERIC,
                                "http://127.0.0.1:8080/internal",
                                List.of(WebhookEventType.TASK_BLOCKED),
                                null,
                                true
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("WEBHOOK_URL_BLOCKED"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("webhookUrl"));

        // OWNER tests webhook and gets real HTTP delivery log response
        WebhookDeliveryLogResponse testLog = new WebhookDeliveryLogResponse(
                UUID.randomUUID(),
                webhookId,
                projectId,
                "WEBHOOK_TEST",
                200,
                "{\"ok\":true}",
                1,
                42,
                WebhookDeliveryStatus.SUCCESS,
                true,
                null,
                Instant.now(),
                Instant.now()
        );
        when(webhookService.testWebhook(projectId, webhookId)).thenReturn(testLog);

        mockMvc.perform(post("/api/v1/projects/" + projectId + "/webhooks/" + webhookId + "/test")
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.httpStatus").value(200))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.isTest").value(true));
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
