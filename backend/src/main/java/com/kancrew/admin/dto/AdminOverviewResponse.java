package com.kancrew.admin.dto;

import java.math.BigDecimal;

public record AdminOverviewResponse(
        long totalUsers,
        long activeUsers,
        long suspendedUsers,
        long dau,
        long mau,
        long totalProjects,
        long activeProjects,
        long archivedProjects,
        long totalTasks,
        boolean aiKillSwitchEnabled,
        String aiKillSwitchReason,
        long aiTokensLast30Days,
        BigDecimal aiEstimatedCostUsdLast30Days,
        long aiRequestsLast30Days,
        long aiErrorOrFallbackCountLast30Days
) {
}
