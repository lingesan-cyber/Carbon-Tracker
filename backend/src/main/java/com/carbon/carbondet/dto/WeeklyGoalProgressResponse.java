package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WeeklyGoalProgressResponse(
        Long id,
        Long goalId,
        Integer weekNumber,
        LocalDate weekStartDate,
        LocalDate weekEndDate,
        BigDecimal actualEmission,
        BigDecimal expectedEmission,
        BigDecimal targetTrendEmission,
        BigDecimal reductionPercentage,
        String progressStatus,
        BigDecimal previousWeekEmission,
        BigDecimal weekOverWeekChangeKg,
        BigDecimal weekOverWeekChangePercentage,
        BigDecimal cumulativeEmission,
        BigDecimal dailyAverageEmission,
        BigDecimal baselineEmission,
        BigDecimal targetEmission,
        boolean isCurrentWeek,
        boolean isCompleted
) {
    public WeeklyGoalProgressResponse(
            Long id,
            Long goalId,
            Integer weekNumber,
            LocalDate weekStartDate,
            LocalDate weekEndDate,
            BigDecimal actualEmission,
            BigDecimal expectedEmission,
            BigDecimal targetTrendEmission,
            BigDecimal reductionPercentage,
            String progressStatus) {
        this(
                id, goalId, weekNumber, weekStartDate, weekEndDate, actualEmission,
                expectedEmission, targetTrendEmission, reductionPercentage, progressStatus,
                null, BigDecimal.ZERO, BigDecimal.ZERO, actualEmission,
                BigDecimal.ZERO, expectedEmission, expectedEmission, false, false
        );
    }
}
