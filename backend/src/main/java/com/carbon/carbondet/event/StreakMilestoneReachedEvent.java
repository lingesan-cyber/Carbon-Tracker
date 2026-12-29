package com.carbon.carbondet.event;

/**
 * Published when a user reaches a consecutive activity logging streak milestone.
 */
public record StreakMilestoneReachedEvent(
        Long userId,
        int streakDays
) {}
