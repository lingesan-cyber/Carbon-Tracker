package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record DailyRoutineOverviewResponse(
        List<DailyRoutineResponse> routines,
        RoutineStats stats,
        List<UpcomingRoutineItem> upcoming
) {
    public record RoutineStats(
            long activeCount,
            long pausedCount,
            long completedCount,
            long autoLoggedThisMonth,
            long upcomingCount
    ) {}

    public record UpcomingRoutineItem(
            Long routineId,
            String routineName,
            String category,
            String activityType,
            BigDecimal quantity,
            String unit,
            LocalDate scheduledDate,
            LocalTime loggingTime,
            boolean isToday,
            String todayStatus
    ) {}
}
