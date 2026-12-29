package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record EmployeeEmissionHighlight(
        Long userId,
        String name,
        String email,
        BigDecimal totalEmissionsKg
) {}
