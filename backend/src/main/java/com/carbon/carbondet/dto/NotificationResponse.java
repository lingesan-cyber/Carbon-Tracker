package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;
import java.util.Map;

public record NotificationResponse(
        Long id,
        String title,
        String message,
        String category,
        String notificationType,
        String recipientRole,
        String referenceType,
        Long referenceId,
        String actionUrl,
        String translationKey,
        Map<String, Object> translationParams,
        Long goalId,
        String goalTitle,
        boolean isRead,
        OffsetDateTime createdAt,
        OffsetDateTime readAt
) {}
