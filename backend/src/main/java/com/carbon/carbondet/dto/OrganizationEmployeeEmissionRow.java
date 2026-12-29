package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record OrganizationEmployeeEmissionRow(
        Long userId,
        String employeeCode,
        String department,
        String name,
        String email,
        boolean active,
        BigDecimal totalEmissionsKg,
        BigDecimal transportEmissionsKg,
        BigDecimal electricityEmissionsKg,
        BigDecimal foodEmissionsKg,
        BigDecimal shoppingEmissionsKg,
        BigDecimal wasteEmissionsKg,
        double contributionPercent
) {}
