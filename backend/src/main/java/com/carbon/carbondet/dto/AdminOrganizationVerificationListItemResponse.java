package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record AdminOrganizationVerificationListItemResponse(
        Long id,
        String organizationName,
        String legalOrganizationName,
        String email,
        String contactPersonName,
        String contactPhone,
        String industry,
        String organizationSize,
        OffsetDateTime submittedAt,
        String verificationStatus,
        String accountStatus,
        long documentCount
) {}
