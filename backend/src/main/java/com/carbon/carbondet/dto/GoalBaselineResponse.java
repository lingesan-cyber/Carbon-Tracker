package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record GoalBaselineResponse(
        LocalDate baselineStartDate,
        LocalDate baselineEndDate,
        BigDecimal baselineEmissions,
        long activityCount,
        BigDecimal dailyAverageEmissions
) {
}
