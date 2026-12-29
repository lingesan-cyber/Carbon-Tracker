package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record DailyRoutineExecutionResponse(
        Long id,
        Long routineId,
        String routineName,
        String category,
        String activityType,
        Long activityLogId,
        LocalDate scheduledDate,
        BigDecimal quantity,
        String unit,
        BigDecimal co2eKg,
        String status,
        String errorMessage,
        OffsetDateTime executedAt
) {}
