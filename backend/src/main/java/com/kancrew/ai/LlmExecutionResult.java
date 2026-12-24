package com.kancrew.ai;

public record LlmExecutionResult<T>(
        boolean usedFallback,
        boolean retried,
        AiUsageStatus status,
        String errorCode,
        String message,
        int promptTokens,
        int completionTokens,
        int latencyMs,
        T data
) {
    public static <T> LlmExecutionResult<T> success(
            boolean retried,
            int promptTokens,
            int completionTokens,
            int latencyMs,
            String lastRetryErrorCode,
            T data
    ) {
        return new LlmExecutionResult<>(
                false,
                retried,
                retried ? AiUsageStatus.RETRY_SUCCESS : AiUsageStatus.SUCCESS,
                lastRetryErrorCode,
                null,
                promptTokens,
                completionTokens,
                latencyMs,
                data
        );
    }

    public static <T> LlmExecutionResult<T> fallback(
            String errorCode,
            String message,
            int promptTokens,
            int completionTokens,
            int latencyMs,
            T data
    ) {
        return new LlmExecutionResult<>(
                true,
                promptTokens > 0 || completionTokens > 0,
                AiUsageStatus.FALLBACK,
                errorCode,
                message,
                promptTokens,
                completionTokens,
                latencyMs,
                data
        );
    }
}
