package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record AdminOrganizationListItemResponse(
        Long id,
        String organizationName,
        String email,
        String industry,
        long employeeCount,
        long activeEmployeeCount,
        BigDecimal totalEmissionsKg,
        String status,
        boolean hasLogo,
        OffsetDateTime createdAt
) {}
