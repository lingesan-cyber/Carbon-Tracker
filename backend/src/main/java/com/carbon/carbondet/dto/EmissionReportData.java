package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/**
 * Immutable data transfer structures used exclusively to render official
 * multi-sheet Excel emission reports (.xlsx).
 */
public final class EmissionReportData {

    private EmissionReportData() {}

    public record UserReport(
            String reportTitle,
            String subtitle,
            String name,
            String email,
            String role,
            boolean active,
            String location,
            String organizationName,
            String department,
            String employeeCode,
            LocalDate fromDate,
            LocalDate toDate,
            String periodLabel,
            String categoryFilter,
            LocalDateTime generatedAt,
            BigDecimal totalEmissionsKg,
            long totalActivities,
            BigDecimal averageEmissionKg,
            String highestCategory,
            BigDecimal highestCategoryEmissionsKg,
            List<CategoryRow> categories,
            List<ActivityRow> activities,
            List<MonthlyRow> monthly,
            List<GoalRow> goals,
            List<BadgeRow> badges
    ) {}

    public record OrganizationReport(
            String reportTitle,
            String subtitle,
            Long organizationId,
            String organizationName,
            String organizationEmail,
            String industry,
            String status,
            String contactEmail,
            String contactPhone,
            String location,
            LocalDate fromDate,
            LocalDate toDate,
            String periodLabel,
            LocalDateTime generatedAt,
            long totalEmployees,
            long activeEmployees,
            long totalActivities,
            BigDecimal totalEmissionsKg,
            BigDecimal averageEmissionsPerEmployeeKg,
            String highestEmployeeName,
            BigDecimal highestEmployeeEmissionsKg,
            String lowestEmployeeName,
            BigDecimal lowestEmployeeEmissionsKg,
            String highestCategory,
            BigDecimal highestCategoryEmissionsKg,
            List<CategoryRow> categories,
            List<EmployeeSummaryRow> employees,
            List<OrganizationActivityRow> activities,
            List<MonthlyRow> monthly
    ) {}

    public record CategoryRow(
            String category,
            String displayName,
            long activityCount,
            BigDecimal totalCo2Kg,
            double sharePercent,
            BigDecimal avgCo2Kg
    ) {}

    public record ActivityRow(
            String activityName,
            String category,
            String categoryLabel,
            LocalDate logDate,
            BigDecimal quantity,
            String unit,
            BigDecimal emissionFactor,
            BigDecimal co2eKg
    ) {}

    public record OrganizationActivityRow(
            String employeeName,
            String employeeEmail,
            String department,
            String activityName,
            String category,
            String categoryLabel,
            LocalDate logDate,
            BigDecimal quantity,
            String unit,
            BigDecimal emissionFactor,
            BigDecimal co2eKg
    ) {}

    public record MonthlyRow(
            YearMonth month,
            long activityCount,
            BigDecimal totalCo2Kg,
            double sharePercent,
            BigDecimal momChangeKg,
            Double momChangePercent
    ) {}

    public record EmployeeSummaryRow(
            String name,
            String email,
            String employeeCode,
            String department,
            boolean active,
            long activityCount,
            BigDecimal transportKg,
            BigDecimal electricityKg,
            BigDecimal foodKg,
            BigDecimal shoppingKg,
            BigDecimal wasteKg,
            BigDecimal totalKg,
            double contributionPercent,
            String vsAverageLabel
    ) {}

    public record GoalRow(
            String title,
            String categoryLabel,
            String status,
            String predictionStatus,
            LocalDate startDate,
            LocalDate endDate,
            BigDecimal baselineKg,
            BigDecimal targetReductionPercent,
            BigDecimal targetEmissionsKg,
            BigDecimal currentEmissionsKg,
            BigDecimal currentReductionPercent,
            BigDecimal completionPercent,
            int daysRemaining
    ) {}

    public record BadgeRow(
            String name,
            String category,
            String tier,
            Integer xpReward,
            LocalDate earnedDate
    ) {}

    public record ExportFile(String filename, byte[] bytes) {}
}
