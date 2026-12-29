package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record RecommendationSummaryResponse(
        LocalDate analysisStartDate,
        LocalDate analysisEndDate,
        BigDecimal totalEmissionsKg,
        long totalActivitiesLogged,
        List<TopActivityCategoryResponse> topCategories,
        List<RecommendationItemResponse> recommendations,
        String aiSummary,
        BigDecimal totalPotentialReductionKg,
        BigDecimal totalPotentialReductionPercentage,
        boolean aiAvailable,
        String statusMessage,
        OffsetDateTime generatedAt
) {
}
