package com.carbon.carbondet.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

public record OrganizationTargetUpdateRequest(
        @DecimalMin(value = "0.01", message = "Monthly emission target must be greater than 0")
        @DecimalMax(value = "999999999.99", message = "Monthly emission target must not exceed 999,999,999.99 kg CO2e")
        BigDecimal monthlyEmissionTargetKg
) {}
