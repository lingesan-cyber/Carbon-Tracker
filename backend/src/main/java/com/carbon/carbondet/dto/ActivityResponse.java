package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.ActivityLog;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ActivityResponse(Long id, String category, String activityType, BigDecimal quantity,
                               String unit, LocalDate logDate, BigDecimal emissionFactor,
                               BigDecimal co2eKg) {
    public static ActivityResponse from(ActivityLog activity) {
        return new ActivityResponse(activity.getId(), activity.getCategory(), activity.getActivityType(),
                activity.getQuantity(), activity.getUnit(), activity.getLogDate(),
                activity.getEmissionFactorSnapshot(), activity.getCo2eKg());
    }
}
