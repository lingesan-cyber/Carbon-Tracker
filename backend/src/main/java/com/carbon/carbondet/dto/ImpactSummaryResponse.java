package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.util.List;

public record ImpactSummaryResponse(
        long totalValidActivities,
        BigDecimal totalCo2eReducedKg,
        int unlockedBadgesCount,
        int totalBadgesCount,
        int currentStreak,
        int longestStreak,
        int totalXp,
        List<MilestoneItem> milestones
) {}
