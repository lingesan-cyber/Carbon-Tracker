package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.util.List;

public record AdminOrganizationSummaryResponse(
        long totalOrganizations,
        long activeOrganizations,
        long inactiveOrganizations,
        long totalOrganizationEmployees,
        BigDecimal totalOrganizationEmissionsKg,
        List<String> industries
) {}
