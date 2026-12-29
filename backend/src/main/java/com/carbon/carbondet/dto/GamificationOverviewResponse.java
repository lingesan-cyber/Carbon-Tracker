package com.carbon.carbondet.dto;

import java.util.List;

public record GamificationOverviewResponse(
        EcoLevelInfo ecoLevel,
        ImpactSummaryResponse stats,
        NextChallengeResponse nextChallenge,
        StreakCalendarResponse streakCalendar,
        List<DailyMissionResponse> dailyMissions,
        List<BadgeResponse> badges
) {}
