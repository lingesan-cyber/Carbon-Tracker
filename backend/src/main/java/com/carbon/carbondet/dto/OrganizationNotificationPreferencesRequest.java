package com.carbon.carbondet.dto;

public record OrganizationNotificationPreferencesRequest(
        boolean notifyEmployeeActivity,
        boolean notifyAnalyticsUpdates,
        boolean notifyAccountAlerts
) {}
