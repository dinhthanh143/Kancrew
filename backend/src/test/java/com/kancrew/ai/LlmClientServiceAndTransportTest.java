package com.kancrew.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.ai.AiPolicyGuard.PolicyDecision;
import com.kancrew.ai.LlmProviderTransport.LlmTransportException;
import com.kancrew.ai.LlmProviderTransport.LlmTransportResponse;
import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.config.AiProperties;
import com.kancrew.project.ProjectRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@ExtendWith(MockitoExtension.class)
class LlmClientServiceAndTransportTest {

    @Mock private AiPolicyGuard policyGuard;
    @Mock private LlmProviderTransport transport;
    @Mock private AiUsageLogRepository usageLogRepository;

    private AiProperties properties;
    private LlmClientService llmClientService;

    record SummaryDto(String summary) {
    }

    private static final LlmJsonSchema SUMMARY_SCHEMA = new LlmJsonSchema(LlmJsonSchema.object(
            Map.of("summary", LlmJsonSchema.string(3, 500)),
            List.of("summary")
    ));

    @BeforeEach
    void setUp() {
        properties = new AiProperties();
        properties.setModel("gemini-2.5-flash");
        properties.setMaxRetries(2);
        properties.setTimeoutSeconds(25);

        llmClientService = new LlmClientService(
                properties,
                policyGuard,
                new PromptSanitizer(),
                transport,
                new LlmJsonSchemaValidator(new ObjectMapper()),
                usageLogRepository
        );
        org.mockito.Mockito.lenient()
                .when(usageLogRepository.save(any(AiUsageLog.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void retriesTwiceWithSchemaFeedbackAndLogsRetrySuccess() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(policyGuard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.STORY_BREAKDOWN))
                .thenReturn(PolicyDecision.allow());

        when(transport.generateJson(anyString(), anyString(), anyMap(), anyString()))
                .thenReturn(new LlmTransportResponse("{bad-json", 100, 20))
                .thenReturn(new LlmTransportResponse("{\"summary\":\"a\"}", 120, 15))
                .thenReturn(new LlmTransportResponse("{\"summary\":\"Valid breakdown\"}", 140, 25));

        LlmExecutionResult<SummaryDto> result = llmClientService.execute(new LlmExecutionRequest<>(
                projectId,
                userId,
                ProjectRole.OWNER,
                AiFeature.STORY_BREAKDOWN,
                "Summarize progress",
                "Project metrics:",
                Map.of("story", "User auth"),
                SUMMARY_SCHEMA,
                SummaryDto.class,
                () -> new SummaryDto("Fallback"),
                false
        ));

        assertThat(result.usedFallback()).isFalse();
        assertThat(result.retried()).isTrue();
        assertThat(result.status()).isEqualTo(AiUsageStatus.RETRY_SUCCESS);
        assertThat(result.data().summary()).isEqualTo("Valid breakdown");
        assertThat(result.promptTokens()).isEqualTo(360);
        assertThat(result.completionTokens()).isEqualTo(60);

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(transport, times(3)).generateJson(anyString(), userPromptCaptor.capture(), anyMap(), anyString());
        assertThat(userPromptCaptor.getAllValues().get(2)).contains("[RETRY CORRECTION REQUIRED]");

        ArgumentCaptor<AiUsageLog> logCaptor = ArgumentCaptor.forClass(AiUsageLog.class);
        verify(usageLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getStatus()).isEqualTo(AiUsageStatus.RETRY_SUCCESS);
        assertThat(logCaptor.getValue().getEstimatedCostUsd()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void fallsBackGracefullyWhenRetriesExhaustedAndLogsFallback() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(policyGuard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.WEEKLY_REPORT))
                .thenReturn(PolicyDecision.allow());

        when(transport.generateJson(anyString(), anyString(), anyMap(), anyString()))
                .thenThrow(new LlmTransportException("LLM_TIMEOUT", "Timed out after 25s", true));

        LlmExecutionResult<SummaryDto> result = llmClientService.execute(new LlmExecutionRequest<>(
                projectId,
                userId,
                ProjectRole.OWNER,
                AiFeature.WEEKLY_REPORT,
                "Analyze weekly metrics",
                "Metrics JSON:",
                Map.of("notes", "None"),
                SUMMARY_SCHEMA,
                SummaryDto.class,
                () -> new SummaryDto("Deterministic SQL fallback"),
                true
        ));

        assertThat(result.usedFallback()).isTrue();
        assertThat(result.status()).isEqualTo(AiUsageStatus.FALLBACK);
        assertThat(result.errorCode()).isEqualTo("LLM_TIMEOUT");
        assertThat(result.data().summary()).isEqualTo("Deterministic SQL fallback");

        verify(transport, times(3)).generateJson(anyString(), anyString(), anyMap(), anyString());
        ArgumentCaptor<AiUsageLog> logCaptor = ArgumentCaptor.forClass(AiUsageLog.class);
        verify(usageLogRepository).save(logCaptor.capture());
        assertThat(logCaptor.getValue().getStatus()).isEqualTo(AiUsageStatus.FALLBACK);
        assertThat(logCaptor.getValue().getErrorCode()).isEqualTo("LLM_TIMEOUT");
    }

    @Test
    void killSwitchBlocksImmediatelyInStrictModeAndUsesFallbackInDegradedMode() {
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(policyGuard.evaluate(projectId, userId, ProjectRole.OWNER, AiFeature.BOARD_COPILOT))
                .thenReturn(PolicyDecision.deny(
                        "AI_DISABLED",
                        "AI disabled by admin",
                        new ServiceUnavailableException("AI_DISABLED", "AI disabled by admin")
                ));

        // Strict mode throws 503 AI_DISABLED immediately
        assertThatThrownBy(() -> llmClientService.execute(new LlmExecutionRequest<>(
                projectId,
                userId,
                ProjectRole.OWNER,
                AiFeature.BOARD_COPILOT,
                "Copilot",
                "Command:",
                Map.of("command", "Create task"),
                SUMMARY_SCHEMA,
                SummaryDto.class,
                null,
                false
        )))
                .isInstanceOf(ServiceUnavailableException.class)
                .satisfies(ex -> assertThat(((ServiceUnavailableException) ex).getCode()).isEqualTo("AI_DISABLED"));

        verifyNoInteractions(transport);

        // Fallback-on-policy-block mode (e.g. Weekly Report) returns SQL fallback cleanly
        LlmExecutionResult<SummaryDto> degraded = llmClientService.execute(new LlmExecutionRequest<>(
                projectId,
                userId,
                ProjectRole.OWNER,
                AiFeature.BOARD_COPILOT,
                "Weekly",
                "Metrics:",
                Map.of(),
                SUMMARY_SCHEMA,
                SummaryDto.class,
                () -> new SummaryDto("Fallback without LLM"),
                true
        ));

        assertThat(degraded.usedFallback()).isTrue();
        assertThat(degraded.errorCode()).isEqualTo("AI_DISABLED");
        assertThat(degraded.data().summary()).isEqualTo("Fallback without LLM");
        verify(usageLogRepository).save(any(AiUsageLog.class));
    }

    @Test
    void geminiRestClientTransportSendsApiKeyHeaderStructuredSchemaAndHandlesErrors() {
        AiProperties transportProps = new AiProperties();
        transportProps.setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        transportProps.setModel("gemini-2.5-flash");
        transportProps.setTimeoutSeconds(25);
        transportProps.setApiKey("");

        RestClient.Builder builder = RestClient.builder();
        GeminiRestClientTransport missingKeyTransport = new GeminiRestClientTransport(transportProps, builder);
        assertThatThrownBy(() -> missingKeyTransport.generateJson("sys", "usr", Map.of(), null))
                .isInstanceOf(LlmTransportException.class)
                .satisfies(ex -> {
                    LlmTransportException tx = (LlmTransportException) ex;
                    assertThat(tx.getErrorCode()).isEqualTo("API_KEY_MISSING");
                    assertThat(tx.isRetryable()).isFalse();
                });

        transportProps.setApiKey("test-gemini-key");
        RestClient.Builder mockBuilder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(mockBuilder).build();
        GeminiRestClientTransport realTransport = new GeminiRestClientTransport(transportProps, mockBuilder.build());

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-gemini-key"))
                .andRespond(withSuccess("""
                        {
                          "candidates": [{"content": {"parts": [{"text": "{\\"summary\\":\\"OK\\"}"}]}}],
                          "usageMetadata": {"promptTokenCount": 42, "candidatesTokenCount": 11}
                        }
                        """, MediaType.APPLICATION_JSON));

        LlmTransportResponse resp = realTransport.generateJson(
                "sys prompt",
                "user prompt",
                SUMMARY_SCHEMA.definition(),
                "gemini-2.5-flash"
        );
        assertThat(resp.rawJsonText()).isEqualTo("{\"summary\":\"OK\"}");
        assertThat(resp.promptTokens()).isEqualTo(42);
        assertThat(resp.completionTokens()).isEqualTo(11);
        server.verify();

        server.reset();
        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> realTransport.generateJson("sys", "usr", Map.of(), "gemini-2.5-flash"))
                .isInstanceOf(LlmTransportException.class)
                .satisfies(ex -> {
                    LlmTransportException tx = (LlmTransportException) ex;
                    assertThat(tx.getErrorCode()).isEqualTo("LLM_HTTP_500");
                    assertThat(tx.isRetryable()).isTrue();
                });
    }
}
