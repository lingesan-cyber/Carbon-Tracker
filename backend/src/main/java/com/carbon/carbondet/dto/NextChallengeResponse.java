package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record NextChallengeResponse(
        BadgeResponse badge,
        BigDecimal currentProgress,
        BigDecimal requiredProgress,
        BigDecimal remainingRequired,
        double progressPercentage,
        String remainingUnit,
        String motivationalMessage
) {}
