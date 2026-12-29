package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record OrganizationActionCenterResponse(
        Long organizationId,
        String organizationName,
        String period,
        LocalDate from,
        LocalDate to,
        ParticipationSummary participation,
        TargetTracker target,
        PeriodComparison periodComparison,
        CategoryHighlight topCategory,
        List<ActionAlert> alerts,
        List<RecommendedAction> recommendedActions
) {
    public record ParticipationSummary(
            long totalEmployees,
            long activeEmployees,
            long loggedCount,
            long notLoggedCount,
            double participationPercent
    ) {}

    public record TargetTracker(
            boolean configured,
            BigDecimal monthlyTargetKg,
            BigDecimal currentEmissionsKg,
            BigDecimal remainingBudgetKg,
            BigDecimal exceededByKg,
            double usedPercent,
            double achievementPercent,
            String status
    ) {}

    public record PeriodComparison(
            BigDecimal currentEmissionsKg,
            BigDecimal previousEmissionsKg,
            double changePercent,
            boolean hasPreviousData
    ) {}

    public record CategoryHighlight(
            String category,
            BigDecimal emissionsKg,
            double sharePercent
    ) {}

    public record ActionAlert(
            String code,
            String severity,
            Map<String, Object> params,
            String actionPath
    ) {}

    public record RecommendedAction(
            String code,
            String category,
            String priority,
            Map<String, Object> params,
            String actionPath
    ) {}
}
