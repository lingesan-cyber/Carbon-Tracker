package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record GoalNotificationResponse(
        Long id,
        Long goalId,
        String goalTitle,
        String notificationType,
        String message,
        String eventKey,
        boolean isRead,
        OffsetDateTime createdAt
) {
    public GoalNotificationResponse {
        if (goalTitle == null || goalTitle.isBlank()) {
            goalTitle = "Carbon Goal";
        }
    }

    // 7-parameter constructor for backwards compatibility
    public GoalNotificationResponse(
            Long id,
            Long goalId,
            String goalTitle,
            String notificationType,
            String message,
            boolean isRead,
            OffsetDateTime createdAt
    ) {
        this(id, goalId, goalTitle, notificationType, message, null, isRead, createdAt);
    }
}
