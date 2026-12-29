package com.carbon.carbondet.event;

import java.math.BigDecimal;

/**
 * Published when a user's verified cumulative carbon reduction reaches or exceeds a milestone.
 */
public record CarbonReductionMilestoneReachedEvent(
        Long userId,
        BigDecimal cumulativeVerifiedReductionKg
) {}
