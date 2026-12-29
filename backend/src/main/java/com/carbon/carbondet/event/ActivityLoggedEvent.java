package com.carbon.carbondet.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Published when an activity is successfully logged and committed.
 */
public record ActivityLoggedEvent(
        Long userId,
        Long activityLogId,
        LocalDate logDate,
        String category,
        BigDecimal co2eKg
) {}
