package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record LeaderboardBenchmarkResponse(
        BigDecimal userFootprint,
        BigDecimal communityAverage,
        BigDecimal top10Average,
        BigDecimal nationalAverage,
        boolean nationalAverageAvailable,
        double percentDifferenceFromCommunity,
        double percentile,
        double betterThanPercentage,
        String insightMessage
) {}
