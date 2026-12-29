package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record GoalSummaryStatsResponse(
        long activeGoals,
        long completedGoals,
        BigDecimal averageReductionPercentage,
        long goalsAtRisk,
        BigDecimal totalTargetReductionKg,
        BigDecimal totalAchievedReductionKg,
        boolean isNetReduction
) {
    public GoalSummaryStatsResponse(
            long activeGoals,
            long completedGoals,
            BigDecimal averageReductionPercentage,
            long goalsAtRisk) {
        this(
                activeGoals,
                completedGoals,
                averageReductionPercentage,
                goalsAtRisk,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                averageReductionPercentage != null && averageReductionPercentage.compareTo(BigDecimal.ZERO) >= 0
        );
    }
}
