package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record CategoryBenchmarkResponse(
        String category,
        String categoryDisplayName,
        BigDecimal userEmissions,
        BigDecimal communityAverage,
        BigDecimal top10Average,
        double percentile,
        BigDecimal difference,
        double percentageDifference,
        String performanceStatus,
        String suggestion
) {}
