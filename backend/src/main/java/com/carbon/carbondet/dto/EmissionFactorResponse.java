package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.EmissionFactor;
import java.math.BigDecimal;

public record EmissionFactorResponse(Long id, String category, String activityType, String unit,
                                     BigDecimal kgCo2ePerUnit, Boolean isActive) {
    public static EmissionFactorResponse from(EmissionFactor factor) {
        return new EmissionFactorResponse(factor.getId(), factor.getCategory(), factor.getActivityType(),
                factor.getUnit(), factor.getKgCo2ePerUnit(), factor.getIsActive());
    }
}
