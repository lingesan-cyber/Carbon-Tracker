package com.carbon.carbondet.dto;

import java.time.LocalDate;
import java.util.List;

public record LeaderboardOverviewResponse(
        String period,
        String periodLabel,
        LocalDate startDate,
        LocalDate endDate,
        int totalEligibleUsers,
        boolean cohortThresholdMet,
        int minCohortThreshold,
        String lastUpdated,
        LeaderboardMyPerformanceResponse myPerformance,
        LeaderboardBenchmarkResponse benchmark,
        List<LeaderboardUserRankResponse> topLeaders,
        List<CategoryBenchmarkResponse> categoryBenchmarks,
        GamificationOverviewResponse achievements
) {}
