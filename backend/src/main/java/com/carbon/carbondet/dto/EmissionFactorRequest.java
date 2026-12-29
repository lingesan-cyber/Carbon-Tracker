package com.carbon.carbondet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record EmissionFactorRequest(
        @NotBlank String category,
        @NotBlank String activityType,
        @NotBlank String unit,
        @NotNull @DecimalMin("0.0") BigDecimal kgCo2ePerUnit,
        Boolean isActive) {
}
