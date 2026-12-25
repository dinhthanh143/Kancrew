package com.kancrew.admin.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record UpdateProjectAiConfigRequest(
        Boolean aiEnabled,
        Boolean allowMemberAi,
        @Min(value = 0, message = "AI monthly quota must be >= 0")
        @Max(value = 100_000_000, message = "AI monthly quota must be <= 100,000,000")
        Integer aiMonthlyQuota
) {
}
