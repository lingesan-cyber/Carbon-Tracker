package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.util.List;

public record TopActivityCategoryResponse(
        String category,
        BigDecimal totalEmissionsKg,
        long activityCount,
        BigDecimal percentageOfTotal,
        List<String> topActivities
) {
}
