package com.carbon.carbondet.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record StreakCalendarResponse(
        int year,
        int month,
        int currentStreak,
        int longestStreak,
        int activeDaysThisMonth,
        int daysInMonth,
        double consistencyPercentage,
        List<LocalDate> activeDates,
        Map<String, DateActivitySummary> dateSummaries
) {}
