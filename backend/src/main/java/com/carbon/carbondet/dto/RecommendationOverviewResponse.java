package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record RecommendationOverviewResponse(
        BigDecimal totalEmissions30DaysKg,
        String highestEmissionCategory,
        BigDecimal highestCategoryEmissionsKg,
        BigDecimal highestCategoryPercentage,
        long totalActivitiesLogged,
        BigDecimal potentialMonthlyReductionKg,
        BigDecimal potentialMonthlyReductionPercentage,
        OffsetDateTime lastGeneratedAt,
        RecommendationSummaryResponse latestRecommendation,
        boolean hasActivities,
        boolean hasGeneratedRecommendations
) {}
