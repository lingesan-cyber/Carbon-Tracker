package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record OrganizationAuditLogResponse(
        Long id,
        Long organizationId,
        Long actorAdminId,
        String actorEmail,
        String actionType,
        String summary,
        OffsetDateTime createdAt
) {}
