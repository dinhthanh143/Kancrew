package com.kancrew.ai.dto;

import java.util.List;
import java.util.UUID;

public record StoryBreakdownPreviewResponse(
        UUID projectId,
        UUID storyId,
        String storyTitle,
        String model,
        boolean usedFallback,
        boolean retried,
        String fallbackReason,
        boolean allowManualEntry,
        List<StoryBreakdownDraftResponse> drafts
) {
}
