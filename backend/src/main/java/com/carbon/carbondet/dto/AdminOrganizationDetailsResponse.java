package com.carbon.carbondet.dto;

public record AdminOrganizationDetailsResponse(
        OrganizationResponse profile,
        OrganizationAnalyticsResponse analytics,
        long inactiveEmployeeCount
) {}
