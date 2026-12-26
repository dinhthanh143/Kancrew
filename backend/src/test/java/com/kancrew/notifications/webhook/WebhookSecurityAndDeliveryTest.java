package com.kancrew.notifications.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.config.WebhookProperties;
import com.kancrew.notifications.webhook.WebhookTransportClient.HttpDeliveryOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.InetAddress;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookSecurityAndDeliveryTest {

    @Mock private ProjectWebhookRepository webhookRepository;
    @Mock private WebhookDeliveryLogRepository deliveryLogRepository;
    @Mock private WebhookTransportClient transportClient;

    private WebhookProperties properties;
    private WebhookUrlValidator validator;
    private WebhookSigningService signingService;
    private WebhookDeliveryService deliveryService;

    @BeforeEach
    void setUp() {
        properties = new WebhookProperties();
        properties.setDefaultSigningSecret("test-hmac-secret-kancrew");
        properties.setRequireHttps(false);
        properties.setMaxRetries(2);

        WebhookUrlValidator.DnsResolver resolver = host -> {
            if ("public-hook.example.com".equals(host) || "bot.zalo.example".equals(host)) {
                return new InetAddress[] { InetAddress.getByAddress(host, new byte[] { 93, (byte) 184, (byte) 216, 34 }) };
            }
            if ("rebind.example.com".equals(host)) {
                return new InetAddress[] { InetAddress.getByAddress(host, new byte[] { 127, 0, 0, 1 }) };
            }
            return InetAddress.getAllByName(host);
        };

        validator = new WebhookUrlValidator(properties, resolver);
        signingService = new WebhookSigningService(properties);
        deliveryService = new WebhookDeliveryService(
                webhookRepository,
                deliveryLogRepository,
                validator,
                signingService,
                new WebhookPayloadFormatter(),
                transportClient,
                properties,
                new ObjectMapper(),
                ms -> {} // zero sleep during unit test
        );
    }

    @Test
    void ssrfValidatorBlocksLoopbackPrivateMetadataAndDnsRebinding() {
        List<String> unsafeUrls = List.of(
                "http://127.0.0.1:8080/hook",
                "http://localhost:8080/hook",
                "http://0.0.0.0:8080/hook",
                "https://10.0.0.8/internal",
                "https://172.16.0.5/hook",
                "https://192.168.1.10/hook",
                "https://100.64.0.1/cgnat",
                "https://198.18.0.1/benchmark",
                "http://169.254.169.254/latest/meta-data/",
                "http://[::1]:8080/hook",
                "http://[::ffff:127.0.0.1]/hook",
                "http://[::ffff:169.254.169.254]/latest/meta-data/",
                "https://[fc00::1]/hook",
                "https://[fd12::1]/hook",
                "https://[fe80::1]/hook",
                "http://service.internal/hook",
                "https://rebind.example.com/hook",
                "https://user:pass@public-hook.example.com/hook",
                "file:///etc/passwd"
        );

        for (String url : unsafeUrls) {
            assertThatThrownBy(() -> validator.validateUrlOrThrow(url, "webhookUrl"))
                    .as("Expected SSRF rejection for URL: %s", url)
                    .isInstanceOf(BadRequestException.class);
        }

        // Valid public hostname passes
        String safe = validator.validateUrlOrThrow("https://bot.zalo.example/webhook/kc", "webhookUrl");
        assertThat(safe).isEqualTo("https://bot.zalo.example/webhook/kc");

        // Strict HTTPS rejects plain HTTP in production mode
        properties.setRequireHttps(true);
        assertThatThrownBy(() -> validator.validateUrlOrThrow("http://public-hook.example.com/hook", "webhookUrl"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void signingServiceEncryptsSecretAndBuildsHmacSignature() {
        String encrypted = signingService.encryptSecretIfPresent("my-zalo-secret");
        assertThat(encrypted).startsWith("enc:v1:").doesNotContain("my-zalo-secret");

        ProjectWebhook wh = new ProjectWebhook();
        wh.setSigningSecretEncrypted(encrypted);
        assertThat(signingService.resolveSigningSecret(wh)).isEqualTo("my-zalo-secret");

        String sig = signingService.buildSignatureHeader("my-zalo-secret", 1735000000L, "{\"event\":\"WEBHOOK_TEST\"}");
        assertThat(sig).matches("^t=1735000000,v1=[0-9a-f]{64}$");
    }

    @Test
    void deliveryServiceRetriesOn5xxAndSignsHmacPayload() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID webhookId = UUID.randomUUID();

        ProjectWebhook wh = new ProjectWebhook();
        wh.setId(webhookId);
        wh.setProjectId(projectId);
        wh.setName("Zalo PM");
        wh.setProvider(WebhookProvider.ZALO_BOT);
        wh.setWebhookUrl("https://bot.zalo.example/hook");
        wh.setEvents(List.of("TASK_BLOCKED", "WEBHOOK_TEST"));
        wh.setActive(true);

        when(transportClient.postJson(eq("https://bot.zalo.example/hook"), anyString(), any()))
                .thenReturn(new HttpDeliveryOutcome(503, "Service busy"))
                .thenReturn(new HttpDeliveryOutcome(502, "Bad gateway"))
                .thenReturn(new HttpDeliveryOutcome(200, "{\"ok\":true}"));
        when(deliveryLogRepository.save(any(WebhookDeliveryLog.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookDeliveryLog logResult = deliveryService.deliverTest(wh, "Kancrew Core");

        assertThat(logResult.getStatus()).isEqualTo(WebhookDeliveryStatus.SUCCESS);
        assertThat(logResult.getHttpStatus()).isEqualTo(200);
        assertThat(logResult.getAttemptCount()).isEqualTo(3);
        assertThat(logResult.isTest()).isTrue();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> headerCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(transportClient, times(3)).postJson(
                eq("https://bot.zalo.example/hook"),
                bodyCaptor.capture(),
                headerCaptor.capture()
        );
        assertThat(bodyCaptor.getValue()).contains("\"event\":\"WEBHOOK_TEST\"").contains("\"text\":");
        assertThat(headerCaptor.getValue().get("X-Kancrew-Signature")).startsWith("t=").contains(",v1=");
        assertThat(headerCaptor.getValue().get("X-Kancrew-Event")).isEqualTo("WEBHOOK_TEST");
    }

    @Test
    void deliveryServiceStopsOn4xxAndLogsBlockedSsrfWithoutCallingHttpClient() throws Exception {
        UUID projectId = UUID.randomUUID();

        ProjectWebhook badClientHook = new ProjectWebhook();
        badClientHook.setId(UUID.randomUUID());
        badClientHook.setProjectId(projectId);
        badClientHook.setName("n8n flow");
        badClientHook.setProvider(WebhookProvider.N8N);
        badClientHook.setWebhookUrl("https://public-hook.example.com/400");
        badClientHook.setEvents(List.of("TASK_BLOCKED"));
        badClientHook.setActive(true);

        when(transportClient.postJson(eq("https://public-hook.example.com/400"), anyString(), any()))
                .thenReturn(new HttpDeliveryOutcome(400, "Bad payload"));
        when(deliveryLogRepository.save(any(WebhookDeliveryLog.class))).thenAnswer(inv -> inv.getArgument(0));

        WebhookDeliveryLog failed400 = deliveryService.deliverTest(badClientHook, "Kancrew");
        assertThat(failed400.getStatus()).isEqualTo(WebhookDeliveryStatus.FAILED);
        assertThat(failed400.getHttpStatus()).isEqualTo(400);
        assertThat(failed400.getAttemptCount()).isEqualTo(1);

        ProjectWebhook ssrfHook = new ProjectWebhook();
        ssrfHook.setId(UUID.randomUUID());
        ssrfHook.setProjectId(projectId);
        ssrfHook.setName("Rebind Trap");
        ssrfHook.setProvider(WebhookProvider.GENERIC);
        ssrfHook.setWebhookUrl("https://rebind.example.com/internal");
        ssrfHook.setEvents(List.of("TASK_BLOCKED"));
        ssrfHook.setActive(true);

        WebhookDeliveryLog blocked = deliveryService.deliverTest(ssrfHook, "Kancrew");
        assertThat(blocked.getStatus()).isEqualTo(WebhookDeliveryStatus.BLOCKED_SSRF);
        verify(transportClient, never()).postJson(eq("https://rebind.example.com/internal"), anyString(), any());
    }
}
