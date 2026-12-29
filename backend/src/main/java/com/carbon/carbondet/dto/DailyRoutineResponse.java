package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

public record DailyRoutineResponse(
        Long id,
        String routineName,
        String category,
        String activityType,
        BigDecimal quantity,
        String unit,
        String repeatFrequency,
        List<String> daysOfWeek,
        LocalDate startDate,
        LocalDate endDate,
        LocalTime loggingTime,
        boolean autoLogEnabled,
        String status,
        LocalDate lastGeneratedDate,
        LocalDate nextScheduledDate,
        boolean scheduledToday,
        String todayStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
