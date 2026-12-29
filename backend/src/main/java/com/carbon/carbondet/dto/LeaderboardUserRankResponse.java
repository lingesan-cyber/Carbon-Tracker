package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record LeaderboardUserRankResponse(
        Long userId,
        int rank,
        String displayName,
        boolean isCurrentUser,
        BigDecimal carbonFootprint,
        int ecoScore,
        String ecoBadge,
        String ecoBadgeIcon,
        int streak
) {}
