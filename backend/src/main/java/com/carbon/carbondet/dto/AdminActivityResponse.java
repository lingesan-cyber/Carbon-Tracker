package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.ActivityLog;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AdminActivityResponse(
        Long id,
        Long userId,
        String userName,
        String userEmail,
        String category,
        String activityType,
        BigDecimal quantity,
        String unit,
        LocalDate logDate,
        BigDecimal co2eKg) {
    public static AdminActivityResponse from(ActivityLog activity) {
        return new AdminActivityResponse(activity.getId(), activity.getUser().getId(), activity.getUser().getName(),
                activity.getUser().getEmail(), activity.getCategory(), activity.getActivityType(),
                activity.getQuantity(), activity.getUnit(), activity.getLogDate(), activity.getCo2eKg());
    }
}
