package com.kancrew.ai;

import com.kancrew.project.ProjectRole;

import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public record LlmExecutionRequest<T>(
        UUID projectId,
        UUID userId,
        ProjectRole actorRole,
        AiFeature feature,
        String systemInstruction,
        String userPromptIntro,
        Map<String, String> untrustedInputs,
        LlmJsonSchema schema,
        Class<T> responseType,
        Supplier<T> fallbackSupplier,
        boolean fallbackOnPolicyBlock
) {
}
