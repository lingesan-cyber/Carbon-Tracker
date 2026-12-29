package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record OrganizationResponse(
        Long id,
        String organizationName,
        String name,
        String email,
        String status,
        String role,
        String accountType,
        long employeeCount,
        long activeEmployeeCount,
        String contactEmail,
        String contactPhone,
        String website,
        String address,
        String industry,
        boolean hasLogo,
        String logoUrl,
        boolean notifyEmployeeActivity,
        boolean notifyAnalyticsUpdates,
        boolean notifyAccountAlerts,
        String verificationStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public OrganizationResponse(
            Long id,
            String organizationName,
            String name,
            String email,
            String status,
            String role,
            String accountType,
            long employeeCount,
            OffsetDateTime createdAt) {
        this(
                id,
                organizationName,
                name,
                email,
                status,
                role,
                accountType,
                employeeCount,
                0L,
                null,
                null,
                null,
                null,
                null,
                false,
                null,
                true,
                true,
                true,
                "APPROVED",
                createdAt,
                null
        );
    }
}
