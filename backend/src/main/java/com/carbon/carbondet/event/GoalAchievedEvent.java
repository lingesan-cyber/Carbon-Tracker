package com.carbon.carbondet.event;

import java.math.BigDecimal;

/**
 * Published when a reduction goal transitions to COMPLETED.
 */
public record GoalAchievedEvent(
        Long userId,
        Long goalId,
        BigDecimal achievedReductionKg
) {}
