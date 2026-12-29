package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record RecommendationHistorySummaryResponse(
        Long id,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal totalEmissionsKg,
        long totalActivitiesLogged,
        BigDecimal totalPotentialReductionKg,
        BigDecimal totalPotentialReductionPercentage,
        int recommendationsCount,
        String aiSummary,
        String language,
        OffsetDateTime createdAt
) {}
