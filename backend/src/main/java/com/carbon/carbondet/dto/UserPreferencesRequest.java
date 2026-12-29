package com.carbon.carbondet.dto;

import jakarta.validation.constraints.Size;

public record UserPreferencesRequest(
        @Size(max = 16) String preferredLanguage,
        Boolean emailGoalNotifications
) {}
