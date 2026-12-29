package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record OrganizationVerificationHistoryResponse(
        Long id,
        String previousStatus,
        String newStatus,
        Long actorAdminId,
        String actorEmail,
        String notes,
        OffsetDateTime createdAt
) {}
