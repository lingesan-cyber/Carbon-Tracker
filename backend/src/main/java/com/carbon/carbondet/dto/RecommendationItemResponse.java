package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record RecommendationItemResponse(
        String category,
        String activityName,
        BigDecimal currentEmissionsKg,
        String emissionPattern,
        String action,
        String rationale,
        BigDecimal estimatedPotentialReductionKg,
        String difficulty,
        String impact
) {
}
