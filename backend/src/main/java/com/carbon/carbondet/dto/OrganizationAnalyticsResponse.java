package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record OrganizationAnalyticsResponse(
        Long organizationId,
        String organizationName,
        LocalDate from,
        LocalDate to,
        String period,
        Long selectedEmployeeUserId,
        long totalEmployees,
        long activeEmployees,
        BigDecimal totalEmissionsKg,
        BigDecimal averageEmissionsPerEmployeeKg,
        EmployeeEmissionHighlight highestEmissionEmployee,
        EmployeeEmissionHighlight lowestEmissionEmployee,
        List<DailyEmissionResponse> dailyTrends,
        List<WeeklyEmissionResponse> weeklyTrends,
        List<MonthlyEmissionResponse> monthlyTrends,
        List<CategoryEmissionResponse> categoryBreakdown,
        List<OrganizationEmployeeEmissionRow> employeeEmissions
) {}
