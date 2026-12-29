package com.carbon.carbondet.dto;

import com.carbon.carbondet.entity.Badge;
import com.carbon.carbondet.entity.UserBadge;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record BadgeResponse(
        Long id,
        String name,
        String description,
        String icon,
        String criteriaType,
        BigDecimal criteriaValue,
        String tier,
        String category,
        Integer xpReward,
        OffsetDateTime earnedAt,
        Boolean unlocked,
        BigDecimal currentProgress,
        BigDecimal requiredProgress,
        Double progressPercentage,
        BigDecimal remainingProgress
) {
    public BadgeResponse(Long id, String name, String description, String icon,
                         String criteriaType, BigDecimal criteriaValue, OffsetDateTime earnedAt) {
        this(id, name, description, icon, criteriaType, criteriaValue, "BRONZE", "GENERAL", 50,
                earnedAt, earnedAt != null,
                earnedAt != null ? criteriaValue : BigDecimal.ZERO,
                criteriaValue,
                earnedAt != null ? 100.0 : 0.0,
                earnedAt != null ? BigDecimal.ZERO : criteriaValue);
    }

    public static BadgeResponse available(Badge badge) {
        return new BadgeResponse(
                badge.getId(),
                badge.getName(),
                badge.getDescription(),
                badge.getIcon(),
                badge.getCriteriaType(),
                badge.getCriteriaValue(),
                badge.getTier() != null ? badge.getTier() : "BRONZE",
                badge.getCategory() != null ? badge.getCategory() : "GENERAL",
                badge.getXpReward() != null ? badge.getXpReward() : 50,
                null,
                false,
                BigDecimal.ZERO,
                badge.getCriteriaValue(),
                0.0,
                badge.getCriteriaValue()
        );
    }

    public static BadgeResponse earned(UserBadge userBadge) {
        Badge badge = userBadge.getBadge();
        return new BadgeResponse(
                badge.getId(),
                badge.getName(),
                badge.getDescription(),
                badge.getIcon(),
                badge.getCriteriaType(),
                badge.getCriteriaValue(),
                badge.getTier() != null ? badge.getTier() : "BRONZE",
                badge.getCategory() != null ? badge.getCategory() : "GENERAL",
                badge.getXpReward() != null ? badge.getXpReward() : 50,
                userBadge.getEarnedAt(),
                true,
                badge.getCriteriaValue(),
                badge.getCriteriaValue(),
                100.0,
                BigDecimal.ZERO
        );
    }

    public static BadgeResponse withProgress(
            Badge badge,
            OffsetDateTime earnedAt,
            boolean unlocked,
            BigDecimal currentProgress,
            BigDecimal requiredProgress,
            double progressPercentage,
            BigDecimal remainingProgress
    ) {
        return new BadgeResponse(
                badge.getId(),
                badge.getName(),
                badge.getDescription(),
                badge.getIcon(),
                badge.getCriteriaType(),
                badge.getCriteriaValue(),
                badge.getTier() != null ? badge.getTier() : "BRONZE",
                badge.getCategory() != null ? badge.getCategory() : "GENERAL",
                badge.getXpReward() != null ? badge.getXpReward() : 50,
                earnedAt,
                unlocked,
                currentProgress,
                requiredProgress,
                progressPercentage,
                remainingProgress
        );
    }
}
