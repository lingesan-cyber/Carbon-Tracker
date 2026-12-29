package com.carbon.carbondet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record DailyRoutineRequest(
        @NotBlank @Size(max = 120) String routineName,
        @NotBlank @Size(max = 50) String category,
        @NotBlank @Size(max = 80) String activityType,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal quantity,
        @NotBlank @Size(max = 40) String unit,
        @NotBlank String repeatFrequency,
        List<String> daysOfWeek,
        @NotNull LocalDate startDate,
        LocalDate endDate,
        LocalTime loggingTime,
        Boolean autoLogEnabled
) {}
