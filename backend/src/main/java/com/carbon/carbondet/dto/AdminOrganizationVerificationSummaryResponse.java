package com.carbon.carbondet.dto;

public record AdminOrganizationVerificationSummaryResponse(
        long totalApplications,
        long pendingApplications,
        long approvedOrganizations,
        long rejectedApplications
) {}
