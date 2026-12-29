package com.carbon.carbondet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ActivityRequest(
        Long emissionFactorId,
        @NotBlank String category,
        @NotBlank String activityType,
        @NotNull @DecimalMin(value = "0.0001") BigDecimal quantity,
        @NotBlank String unit,
        @NotNull LocalDate logDate) {
}
