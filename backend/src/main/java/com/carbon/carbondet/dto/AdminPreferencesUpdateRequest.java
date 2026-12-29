package com.carbon.carbondet.dto;

import jakarta.validation.constraints.Size;

public record AdminPreferencesUpdateRequest(
        @Size(max = 16, message = "Language code must not exceed 16 characters")
        String preferredLanguage,
        Boolean adminEmailNotifications,
        Boolean adminInAppNotifications,
        Boolean orgVerificationNotifications,
        Boolean supportTicketNotifications
) {
}
