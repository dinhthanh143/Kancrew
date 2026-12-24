package com.kancrew.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.kancrew.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class GeminiRestClientTransport implements LlmProviderTransport {

    private final AiProperties properties;
    private final RestClient restClient;

    @Autowired
    public GeminiRestClientTransport(AiProperties properties, RestClient.Builder builder) {
        this(properties, buildTimeoutClient(properties, builder));
    }

    GeminiRestClientTransport(AiProperties properties, RestClient restClient) {
        this.properties = properties;
        this.restClient = restClient;
    }

    private static RestClient buildTimeoutClient(AiProperties properties, RestClient.Builder builder) {
        int timeoutSeconds = properties.getTimeoutSeconds() > 0 ? properties.getTimeoutSeconds() : 25;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return builder.requestFactory(factory).build();
    }

    @Override
    public LlmTransportResponse generateJson(
            String systemPrompt,
            String userPrompt,
            Map<String, Object> responseSchema,
            String model
    ) {
        String apiKey = properties.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new LlmTransportException("API_KEY_MISSING", "AI provider API key is not configured", false);
        }

        String effectiveModel = (model != null && !model.isBlank()) ? model : properties.getModel();
        String url = normalizeBaseUrl(properties.getBaseUrl()) + "/models/{model}:generateContent";

        Map<String, Object> requestBody = buildGeminiPayload(systemPrompt, userPrompt, responseSchema);

        try {
            JsonNode response = restClient.post()
                    .uri(url, effectiveModel)
                    .header("x-goog-api-key", apiKey.trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                throw new LlmTransportException("LLM_EMPTY_RESPONSE", "Empty response body from LLM provider", true);
            }

            String text = extractCandidateText(response);
            int promptTokens = response.path("usageMetadata").path("promptTokenCount").asInt(0);
            int completionTokens = response.path("usageMetadata").path("candidatesTokenCount").asInt(0);
            return new LlmTransportResponse(text, promptTokens, completionTokens);
        } catch (LlmTransportException ex) {
            throw ex;
        } catch (ResourceAccessException ex) {
            boolean timedOut = containsCause(ex, SocketTimeoutException.class);
            String code = timedOut ? "LLM_TIMEOUT" : "LLM_NETWORK_ERROR";
            log.warn("LLM transport failure code={}", code);
            throw new LlmTransportException(code, "LLM provider request failed: " + code, true, ex);
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            boolean retryable = status == 429 || status >= 500;
            String code = "LLM_HTTP_" + status;
            log.warn("LLM provider HTTP error status={}", status);
            throw new LlmTransportException(code, "LLM provider returned HTTP " + status, retryable, ex);
        } catch (Exception ex) {
            log.warn("Unexpected LLM transport error type={}", ex.getClass().getSimpleName());
            throw new LlmTransportException("LLM_CLIENT_ERROR", "Unexpected LLM client error", true, ex);
        }
    }

    static Map<String, Object> buildGeminiPayload(
            String systemPrompt,
            String userPrompt,
            Map<String, Object> responseSchema
    ) {
        Map<String, Object> generationConfig = new LinkedHashMap<>();
        generationConfig.put("responseMimeType", "application/json");
        generationConfig.put("temperature", 0.2);
        if (responseSchema != null && !responseSchema.isEmpty()) {
            generationConfig.put("responseSchema", responseSchema);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("system_instruction", Map.of("parts", List.of(Map.of("text", systemPrompt))));
        payload.put("contents", List.of(Map.of(
                "role", "user",
                "parts", List.of(Map.of("text", userPrompt))
        )));
        payload.put("generationConfig", generationConfig);
        return payload;
    }

    private String extractCandidateText(JsonNode response) {
        JsonNode candidates = response.path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw new LlmTransportException("LLM_NO_CANDIDATES", "LLM returned no candidates", true);
        }
        JsonNode parts = candidates.get(0).path("content").path("parts");
        if (!parts.isArray() || parts.isEmpty()) {
            throw new LlmTransportException("LLM_EMPTY_CANDIDATE", "LLM candidate contained no content parts", true);
        }
        String text = parts.get(0).path("text").asText("");
        if (text.isBlank()) {
            throw new LlmTransportException("LLM_EMPTY_TEXT", "LLM candidate text was blank", true);
        }
        return text;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String raw = (baseUrl == null || baseUrl.isBlank())
                ? "https://generativelanguage.googleapis.com/v1beta"
                : baseUrl.trim();
        return raw.endsWith("/") ? raw.substring(0, raw.length() - 1) : raw;
    }

    private static boolean containsCause(Throwable throwable, Class<? extends Throwable> target) {
        Throwable cursor = throwable;
        while (cursor != null) {
            if (target.isInstance(cursor)) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}
