package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record LeaderboardMyPerformanceResponse(
        int rank,
        int totalParticipants,
        int ecoScore,
        BigDecimal carbonFootprint,
        double percentile,
        int streak,
        int earnedBadgesCount,
        String currentBadgeName,
        String currentBadgeIcon,
        String trend
) {}
