package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record OrganizationEmployeeResponse(
        Long id,
        Long userId,
        Long organizationId,
        String organizationName,
        String name,
        String email,
        boolean active,
        String department,
        String jobTitle,
        String employeeCode,
        String city,
        String country,
        long totalActivities,
        BigDecimal totalEmissionsKg,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
