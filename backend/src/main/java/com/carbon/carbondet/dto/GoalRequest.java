package com.carbon.carbondet.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.LocalDate;

public record GoalRequest(
        @NotBlank String title,
        String description,
        BigDecimal targetValue,
        BigDecimal currentValue,
        String unit,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal targetReductionPercentage,
        BigDecimal baselineEmissions,
        Integer durationDays,
        String category) {

    public GoalRequest(
            String title,
            String description,
            BigDecimal targetValue,
            BigDecimal currentValue,
            String unit,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal targetReductionPercentage,
            BigDecimal baselineEmissions,
            Integer durationDays) {
        this(title, description, targetValue, currentValue, unit, startDate, endDate, targetReductionPercentage, baselineEmissions, durationDays, null);
    }
}
