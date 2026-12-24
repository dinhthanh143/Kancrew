package com.kancrew.ai;

import com.kancrew.ai.AiPolicyGuard.PolicyDecision;
import com.kancrew.ai.LlmJsonSchemaValidator.LlmSchemaValidationException;
import com.kancrew.ai.LlmProviderTransport.LlmTransportException;
import com.kancrew.ai.LlmProviderTransport.LlmTransportResponse;
import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

@Slf4j
@Service
public class LlmClientService {

    private static final BigDecimal ONE_MILLION = new BigDecimal("1000000");

    private final AiProperties properties;
    private final AiPolicyGuard policyGuard;
    private final PromptSanitizer promptSanitizer;
    private final LlmProviderTransport transport;
    private final LlmJsonSchemaValidator schemaValidator;
    private final AiUsageLogRepository usageLogRepository;

    public LlmClientService(
            AiProperties properties,
            AiPolicyGuard policyGuard,
            PromptSanitizer promptSanitizer,
            LlmProviderTransport transport,
            LlmJsonSchemaValidator schemaValidator,
            AiUsageLogRepository usageLogRepository
    ) {
        this.properties = properties;
        this.policyGuard = policyGuard;
        this.promptSanitizer = promptSanitizer;
        this.transport = transport;
        this.schemaValidator = schemaValidator;
        this.usageLogRepository = usageLogRepository;
    }

    public <T> LlmExecutionResult<T> execute(LlmExecutionRequest<T> request) {
        long startNanos = System.nanoTime();
        String model = properties.getModel() != null && !properties.getModel().isBlank()
                ? properties.getModel()
                : "gemini-2.5-flash";

        PolicyDecision policyDecision = policyGuard.evaluate(
                request.projectId(),
                request.userId(),
                request.actorRole(),
                request.feature()
        );

        if (!policyDecision.allowed()) {
            if (request.fallbackOnPolicyBlock() && request.fallbackSupplier() != null) {
                int latencyMs = elapsedMillis(startNanos);
                recordUsageLog(request, model, 0, 0, latencyMs, AiUsageStatus.FALLBACK, policyDecision.blockCode());
                return LlmExecutionResult.fallback(
                        policyDecision.blockCode(),
                        policyDecision.message(),
                        0,
                        0,
                        latencyMs,
                        request.fallbackSupplier().get()
                );
            }
            throw policyDecision.strictException();
        }

        String systemPrompt = promptSanitizer.hardenSystemPrompt(request.projectId(), request.systemInstruction());
        String baseUserPrompt = promptSanitizer.buildUntrustedUserPrompt(
                request.userPromptIntro(),
                request.untrustedInputs()
        );
        Map<String, Object> schemaDef = request.schema() != null ? request.schema().definition() : Map.of();

        int maxRetries = Math.max(0, Math.min(2, properties.getMaxRetries()));
        String currentPrompt = baseUserPrompt;
        int totalPromptTokens = 0;
        int totalCompletionTokens = 0;
        String lastErrorCode = null;
        String lastErrorMessage = "AI service temporarily unavailable";

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                LlmTransportResponse transportResp = transport.generateJson(systemPrompt, currentPrompt, schemaDef, model);
                totalPromptTokens += Math.max(0, transportResp.promptTokens());
                totalCompletionTokens += Math.max(0, transportResp.completionTokens());

                T parsed = schemaValidator.validateAndParse(
                        transportResp.rawJsonText(),
                        request.schema(),
                        request.responseType()
                );

                int latencyMs = elapsedMillis(startNanos);
                AiUsageStatus status = attempt == 0 ? AiUsageStatus.SUCCESS : AiUsageStatus.RETRY_SUCCESS;
                recordUsageLog(request, model, totalPromptTokens, totalCompletionTokens, latencyMs, status, lastErrorCode);
                return LlmExecutionResult.success(
                        attempt > 0,
                        totalPromptTokens,
                        totalCompletionTokens,
                        latencyMs,
                        lastErrorCode,
                        parsed
                );
            } catch (LlmSchemaValidationException ex) {
                lastErrorCode = ex.getErrorCode();
                lastErrorMessage = ex.getMessage();
                log.warn("AI JSON schema validation failed attempt={} feature={} code={}",
                        attempt + 1, request.feature(), lastErrorCode);

                if (attempt < maxRetries) {
                    currentPrompt = buildRetryPrompt(baseUserPrompt, ex.getMessage());
                }
            } catch (LlmTransportException ex) {
                lastErrorCode = ex.getErrorCode();
                lastErrorMessage = ex.getMessage();
                log.warn("AI transport failed attempt={} feature={} code={} retryable={}",
                        attempt + 1, request.feature(), lastErrorCode, ex.isRetryable());

                if (!ex.isRetryable() || attempt >= maxRetries) {
                    break;
                }
                currentPrompt = baseUserPrompt;
            }
        }

        int latencyMs = elapsedMillis(startNanos);
        if (request.fallbackSupplier() != null) {
            recordUsageLog(
                    request, model, totalPromptTokens, totalCompletionTokens,
                    latencyMs, AiUsageStatus.FALLBACK, lastErrorCode
            );
            return LlmExecutionResult.fallback(
                    lastErrorCode != null ? lastErrorCode : "AI_FALLBACK",
                    lastErrorMessage,
                    totalPromptTokens,
                    totalCompletionTokens,
                    latencyMs,
                    request.fallbackSupplier().get()
            );
        }

        recordUsageLog(
                request, model, totalPromptTokens, totalCompletionTokens,
                latencyMs, AiUsageStatus.FAILED, lastErrorCode
        );
        throw new ServiceUnavailableException("AI_UNAVAILABLE", "AI generation failed: " + lastErrorMessage);
    }

    private String buildRetryPrompt(String baseUserPrompt, String validationError) {
        return baseUserPrompt + "\n\n[RETRY CORRECTION REQUIRED]\n"
                + "Your previous JSON output failed strict schema validation:\n"
                + validationError + "\n"
                + "Fix every listed issue and output valid JSON matching the schema.";
    }

    private void recordUsageLog(
            LlmExecutionRequest<?> request,
            String model,
            int promptTokens,
            int completionTokens,
            int latencyMs,
            AiUsageStatus status,
            String errorCode
    ) {
        AiUsageLog usageLog = new AiUsageLog();
        usageLog.setProjectId(request.projectId());
        usageLog.setUserId(request.userId());
        usageLog.setFeature(request.feature());
        usageLog.setModel(model);
        usageLog.setPromptTokens(promptTokens);
        usageLog.setCompletionTokens(completionTokens);
        usageLog.setEstimatedCostUsd(estimateCostUsd(promptTokens, completionTokens));
        usageLog.setLatencyMs(latencyMs);
        usageLog.setStatus(status);
        usageLog.setErrorCode(truncate(errorCode, 80));
        usageLogRepository.save(usageLog);
    }

    private BigDecimal estimateCostUsd(int promptTokens, int completionTokens) {
        BigDecimal inputCost = BigDecimal.valueOf(promptTokens)
                .multiply(BigDecimal.valueOf(properties.getInputCostPerMillionUsd()))
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP);
        BigDecimal outputCost = BigDecimal.valueOf(completionTokens)
                .multiply(BigDecimal.valueOf(properties.getOutputCostPerMillionUsd()))
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP);
        return inputCost.add(outputCost).setScale(6, RoundingMode.HALF_UP);
    }

    private static int elapsedMillis(long startNanos) {
        long ms = (System.nanoTime() - startNanos) / 1_000_000L;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, ms));
    }

    private static String truncate(String val, int maxLen) {
        if (val == null || val.length() <= maxLen) {
            return val;
        }
        return val.substring(0, maxLen);
    }
}
