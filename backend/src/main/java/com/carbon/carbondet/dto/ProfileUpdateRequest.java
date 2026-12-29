package com.carbon.carbondet.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ProfileUpdateRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 255) String email,
        @Size(max = 100) String city,
        @Size(max = 100) String country,
        @Size(max = 50) String preferredTransportationMode,
        @Size(max = 50) String preferredDietType,
        @Min(1) @Max(100) Integer householdSize,
        @Size(max = 255) String sustainabilityGoal,
        @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal targetCarbonReductionPercentage) {
}
