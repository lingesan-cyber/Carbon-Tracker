package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record AdminProfileResponse(
        Long id,
        String name,
        String email,
        String phone,
        String role,
        boolean active,
        String preferredLanguage,
        boolean hasProfilePhoto,
        OffsetDateTime profilePhotoUpdatedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime lastLoginAt,
        AdminNotificationPreferences preferences,
        List<AdminActivityItem> recentActivity
) {
    public record AdminNotificationPreferences(
            boolean adminEmailNotifications,
            boolean adminInAppNotifications,
            boolean orgVerificationNotifications,
            boolean supportTicketNotifications,
            boolean securityAlertsNotifications
    ) {}

    public record AdminActivityItem(
            String id,
            String source,
            String action,
            String target,
            String summary,
            OffsetDateTime timestamp
    ) {}
}
