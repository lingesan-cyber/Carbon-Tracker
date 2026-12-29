package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.EmissionReportData.*;
import com.carbon.carbondet.dto.GoalResponse;
import com.carbon.carbondet.dto.OrganizationAnalyticsResponse;
import com.carbon.carbondet.dto.OrganizationEmployeeEmissionRow;
import com.carbon.carbondet.entity.*;
import com.carbon.carbondet.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Generates secure, role-scoped Excel emission reports (.xlsx) by reusing
 * existing repositories, persisted activity emissions, goal progress models,
 * and {@link OrganizationAnalyticsService}.
 */
@Service
public class EmissionReportExportService {

    public static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final Map<String, String> ACTIVITY_DISPLAY_NAMES = Map.ofEntries(
            Map.entry("petrol_car", "Petrol / Gasoline Car"),
            Map.entry("diesel_car", "Diesel Car"),
            Map.entry("electric_car", "Electric Vehicle (EV)"),
            Map.entry("bus_ride", "Public Bus"),
            Map.entry("train_ride", "Train / Rail Transit"),
            Map.entry("subway", "Subway / Metro"),
            Map.entry("flight_short", "Domestic / Short Flight (<1000km)"),
            Map.entry("flight_long", "Long-haul Flight (>1000km)"),
            Map.entry("bicycle", "Bicycle / Walking"),
            Map.entry("grid_electricity", "Grid Electricity"),
            Map.entry("heating_oil", "Heating Oil"),
            Map.entry("solar_power", "Rooftop Solar Generated"),
            Map.entry("beef_meal", "Beef / Lamb Meal"),
            Map.entry("pork_meal", "Pork / Poultry Meal"),
            Map.entry("fish_meal", "Fish / Seafood Meal"),
            Map.entry("vegetarian_meal", "Vegetarian Meal"),
            Map.entry("vegan_meal", "Plant-Based / Vegan Meal"),
            Map.entry("dairy_milk", "Cow Milk / Dairy"),
            Map.entry("landfill_waste", "Landfill / Mixed Garbage"),
            Map.entry("recycled_plastic", "Recycled Plastic / Metal"),
            Map.entry("food_compost", "Organic Waste Composted"),
            Map.entry("clothing_item", "New Fast-Fashion Garment"),
            Map.entry("smartphone", "New Smartphone / Tablet"),
            Map.entry("parcel_delivery", "E-commerce Standard Delivery")
    );

    private static final List<String> DEFAULT_USER_CATEGORIES =
            List.of("TRANSPORTATION", "ENERGY", "FOOD", "SHOPPING", "WASTE");

    private final UserRepository userRepository;
    private final ActivityLogRepository activityRepository;
    private final GoalRepository goalRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationEmployeeRepository employeeRepository;
    private final OrganizationAuthService organizationAuthService;
    private final OrganizationAnalyticsService organizationAnalyticsService;
    private final EmissionReportExcelBuilder excelBuilder;

    public EmissionReportExportService(
            UserRepository userRepository,
            ActivityLogRepository activityRepository,
            GoalRepository goalRepository,
            UserBadgeRepository userBadgeRepository,
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            OrganizationAuthService organizationAuthService,
            OrganizationAnalyticsService organizationAnalyticsService,
            EmissionReportExcelBuilder excelBuilder) {
        this.userRepository = userRepository;
        this.activityRepository = activityRepository;
        this.goalRepository = goalRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.organizationAuthService = organizationAuthService;
        this.organizationAnalyticsService = organizationAnalyticsService;
        this.excelBuilder = excelBuilder;
    }

    // =========================================================================
    // 1. USER — Personal Emission Report (authenticated user ONLY)
    // =========================================================================

    @Transactional(readOnly = true)
    public ExportFile exportPersonalReport(String authenticatedEmail, LocalDate from, LocalDate to, String category) {
        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
        UserReport report = buildUserReport(
                user, null, "Carbon Tracker — Personal Emission Report",
                "Individual Carbon Footprint & Activity Analysis",
                from, to, category);
        return new ExportFile("Personal_Emission_Report.xlsx", excelBuilder.buildUserReport(report));
    }

    // =========================================================================
    // 2. ADMIN — Platform-Wide Emission Reports
    // =========================================================================

    @Transactional(readOnly = true)
    public ExportFile exportAdminUserReport(Long userId, LocalDate from, LocalDate to, String category) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        OrganizationEmployee emp = employeeRepository.findByUserIdWithOrganization(user.getId()).orElse(null);
        UserReport report = buildUserReport(
                user, emp, "Carbon Tracker — User Emission Report",
                "Administrator Platform Report for " + user.getName(),
                from, to, category);
        return new ExportFile("User_Emission_Report.xlsx", excelBuilder.buildUserReport(report));
    }

    @Transactional(readOnly = true)
    public ExportFile exportAdminOrganizationReport(
            Long organizationId, String period, LocalDate from, LocalDate to, Long employeeUserId) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
        if (employeeUserId != null) {
            return exportSingleEmployeeReport(org, period, from, to, employeeUserId,
                    "Administrator Employee Report — " + org.getOrganizationName());
        }
        OrganizationReport report = buildOrganizationReport(org, period, from, to);
        return new ExportFile("Organization_Emission_Report.xlsx", excelBuilder.buildOrganizationReport(report));
    }

    // =========================================================================
    // 3. ORGANIZATION — Authenticated Organization Reports
    // =========================================================================

    @Transactional(readOnly = true)
    public ExportFile exportOrganizationAllEmployeesReport(
            String orgEmail, String period, LocalDate from, LocalDate to) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        OrganizationReport report = buildOrganizationReport(org, period, from, to);
        return new ExportFile("Organization_Emission_Report.xlsx", excelBuilder.buildOrganizationReport(report));
    }

    @Transactional(readOnly = true)
    public ExportFile exportOrganizationEmployeeReport(
            String orgEmail, Long employeeUserId, String period, LocalDate from, LocalDate to) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        if (employeeUserId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Employee user ID is required");
        }
        return exportSingleEmployeeReport(org, period, from, to, employeeUserId,
                "Organization Employee Report — " + org.getOrganizationName());
    }

    // =========================================================================
    // Internal Builders (reusing existing analytics & persisted calculations)
    // =========================================================================

    private ExportFile exportSingleEmployeeReport(
            Organization org, String period, LocalDate from, LocalDate to, Long employeeUserId, String subtitle) {
        // Strictly enforce organization ownership before loading any employee data
        OrganizationEmployee emp = employeeRepository.findByUserIdAndOrganizationId(employeeUserId, org.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Selected employee does not belong to your organization"));

        // Reuse OrganizationAnalyticsService for consistent period resolution & ownership validation
        OrganizationAnalyticsResponse analytics = organizationAnalyticsService
                .getAnalyticsForOrganization(org, period, from, to, employeeUserId);

        UserReport report = buildUserReport(
                emp.getUser(), emp,
                "Carbon Tracker — Employee Emission Report",
                subtitle,
                analytics.from(), analytics.to(), null);
        return new ExportFile("Employee_Emission_Report.xlsx", excelBuilder.buildUserReport(report));
    }

    private UserReport buildUserReport(
            User user,
            OrganizationEmployee employeeMeta,
            String title,
            String subtitle,
            LocalDate requestedFrom,
            LocalDate requestedTo,
            String rawCategory) {

        String normalizedCategory = normalizeCategoryFilter(rawCategory);
        validateOptionalRange(requestedFrom, requestedTo);

        // Fetch strictly scoped user activities using existing repository methods
        List<ActivityLog> activityLogs = loadUserActivities(user.getId(), requestedFrom, requestedTo, normalizedCategory);

        BigDecimal totalEmissions = sumActivities(activityLogs);
        long totalCount = activityLogs.size();
        BigDecimal avgEmission = totalCount > 0
                ? totalEmissions.divide(BigDecimal.valueOf(totalCount), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        LocalDate[] resolvedRange = resolveEffectiveDates(requestedFrom, requestedTo, activityLogs);
        LocalDate fromDate = resolvedRange[0];
        LocalDate toDate = resolvedRange[1];
        String periodLabel = formatPeriodLabel(fromDate, toDate, requestedFrom == null && requestedTo == null);

        List<CategoryRow> categoryRows = buildCategoryRowsFromActivities(
                activityLogs, totalEmissions, normalizedCategory == null ? DEFAULT_USER_CATEGORIES : List.of(normalizedCategory));

        CategoryRow highestCat = categoryRows.stream()
                .filter(c -> c.totalCo2Kg().compareTo(BigDecimal.ZERO) > 0)
                .max(Comparator.comparing(CategoryRow::totalCo2Kg))
                .orElse(null);

        List<ActivityRow> activityRows = activityLogs.stream()
                .map(a -> new ActivityRow(
                        formatActivityName(a.getActivityType()),
                        safeUpper(a.getCategory()),
                        categoryDisplayName(a.getCategory()),
                        a.getLogDate(),
                        nonNull(a.getQuantity()),
                        a.getUnit() != null ? a.getUnit() : "",
                        nonNull(a.getEmissionFactorSnapshot()),
                        nonNull(a.getCo2eKg())
                ))
                .toList();

        List<MonthlyRow> monthlyRows = buildMonthlyRows(activityLogs, fromDate, toDate, totalEmissions);

        List<GoalRow> goalRows = goalRepository.findAllByUserIdOrderByStartDateDesc(user.getId()).stream()
                .map(GoalResponse::from)
                .map(g -> new GoalRow(
                        g.title(),
                        g.categoryLabel(),
                        g.status(),
                        g.predictionStatus(),
                        g.startDate(),
                        g.endDate(),
                        g.baselineEmissions(),
                        g.targetReductionPercentage(),
                        g.targetEmissions(),
                        Boolean.TRUE.equals(g.hasActivityData()) ? g.currentEmissions() : null,
                        g.currentReductionPercentage(),
                        g.completionPercentage(),
                        g.daysRemaining()
                ))
                .toList();

        List<BadgeRow> badgeRows = userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(user.getId()).stream()
                .map(ub -> new BadgeRow(
                        ub.getBadge() != null ? ub.getBadge().getName() : "Badge",
                        ub.getBadge() != null ? ub.getBadge().getCategory() : "GENERAL",
                        ub.getBadge() != null ? ub.getBadge().getTier() : "BRONZE",
                        ub.getBadge() != null ? ub.getBadge().getXpReward() : 0,
                        ub.getEarnedAt() != null ? ub.getEarnedAt().toLocalDate() : null
                ))
                .toList();

        return new UserReport(
                title,
                subtitle,
                user.getName(),
                user.getEmail(),
                user.getRole() != null ? user.getRole().name() : "USER",
                user.isActive(),
                joinLocation(user.getCity(), null, user.getCountry()),
                employeeMeta != null && employeeMeta.getOrganization() != null
                        ? employeeMeta.getOrganization().getOrganizationName() : null,
                employeeMeta != null ? employeeMeta.getDepartment() : null,
                employeeMeta != null ? employeeMeta.getEmployeeCode() : null,
                fromDate,
                toDate,
                periodLabel,
                normalizedCategory != null ? normalizedCategory : "ALL",
                LocalDateTime.now(),
                totalEmissions.setScale(2, RoundingMode.HALF_UP),
                totalCount,
                avgEmission,
                highestCat != null ? highestCat.displayName() : "None",
                highestCat != null ? highestCat.totalCo2Kg() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                categoryRows,
                activityRows,
                monthlyRows,
                goalRows,
                badgeRows
        );
    }

    private OrganizationReport buildOrganizationReport(
            Organization org, String period, LocalDate requestedFrom, LocalDate requestedTo) {

        // Reuse OrganizationAnalyticsService so numbers match Org/Admin Analytics dashboards identically
        OrganizationAnalyticsResponse analytics = organizationAnalyticsService
                .getAnalyticsForOrganization(org, period, requestedFrom, requestedTo, null);

        List<ActivityLog> orgActivities = activityRepository
                .findAllByOrganizationIdAndLogDateBetween(org.getId(), analytics.from(), analytics.to());

        Map<Long, OrganizationEmployee> empByUserId = employeeRepository.findAllByOrganizationId(org.getId()).stream()
                .collect(Collectors.toMap(oe -> oe.getUser().getId(), oe -> oe, (a, b) -> a));

        Map<Long, Long> activityCountByUser = orgActivities.stream()
                .collect(Collectors.groupingBy(a -> a.getUser().getId(), Collectors.counting()));

        Map<String, Long> activityCountByCategory = orgActivities.stream()
                .collect(Collectors.groupingBy(a -> safeUpper(a.getCategory()), Collectors.counting()));

        BigDecimal totalOrgEmissions = nonNull(analytics.totalEmissionsKg()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal avgPerEmployee = nonNull(analytics.averageEmissionsPerEmployeeKg()).setScale(2, RoundingMode.HALF_UP);

        // Category rows anchored on OrganizationAnalyticsService breakdown + activity counts
        List<CategoryRow> categoryRows = new ArrayList<>();
        for (CategoryEmissionResponse ce : analytics.categoryBreakdown()) {
            String catKey = safeUpper(ce.category());
            long count = activityCountByCategory.getOrDefault(catKey, 0L);
            BigDecimal catTotal = nonNull(ce.totalCo2Kg()).setScale(2, RoundingMode.HALF_UP);
            double share = totalOrgEmissions.compareTo(BigDecimal.ZERO) > 0
                    ? catTotal.multiply(BigDecimal.valueOf(100))
                        .divide(totalOrgEmissions, 1, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            BigDecimal avg = count > 0
                    ? catTotal.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            categoryRows.add(new CategoryRow(catKey, categoryDisplayName(catKey), count, catTotal, share, avg));
        }

        CategoryRow highestCat = categoryRows.stream()
                .filter(c -> c.totalCo2Kg().compareTo(BigDecimal.ZERO) > 0)
                .max(Comparator.comparing(CategoryRow::totalCo2Kg))
                .orElse(null);

        // Employee summary rows reusing OrganizationEmployeeEmissionRow values
        List<EmployeeSummaryRow> employeeRows = new ArrayList<>();
        for (OrganizationEmployeeEmissionRow row : analytics.employeeEmissions()) {
            BigDecimal empTotal = nonNull(row.totalEmissionsKg()).setScale(2, RoundingMode.HALF_UP);
            String vsAvg = avgPerEmployee.compareTo(BigDecimal.ZERO) > 0 && empTotal.compareTo(avgPerEmployee) > 0
                    ? "Above Avg" : "Within Avg";
            employeeRows.add(new EmployeeSummaryRow(
                    row.name(),
                    row.email(),
                    row.employeeCode(),
                    row.department(),
                    row.active(),
                    activityCountByUser.getOrDefault(row.userId(), 0L),
                    nonNull(row.transportEmissionsKg()).setScale(2, RoundingMode.HALF_UP),
                    nonNull(row.electricityEmissionsKg()).setScale(2, RoundingMode.HALF_UP),
                    nonNull(row.foodEmissionsKg()).setScale(2, RoundingMode.HALF_UP),
                    nonNull(row.shoppingEmissionsKg()).setScale(2, RoundingMode.HALF_UP),
                    nonNull(row.wasteEmissionsKg()).setScale(2, RoundingMode.HALF_UP),
                    empTotal,
                    row.contributionPercent(),
                    vsAvg
            ));
        }

        List<OrganizationActivityRow> activityRows = orgActivities.stream()
                .map(a -> {
                    OrganizationEmployee emp = empByUserId.get(a.getUser().getId());
                    return new OrganizationActivityRow(
                            a.getUser().getName(),
                            a.getUser().getEmail(),
                            emp != null ? emp.getDepartment() : null,
                            formatActivityName(a.getActivityType()),
                            safeUpper(a.getCategory()),
                            categoryDisplayName(a.getCategory()),
                            a.getLogDate(),
                            nonNull(a.getQuantity()),
                            a.getUnit() != null ? a.getUnit() : "",
                            nonNull(a.getEmissionFactorSnapshot()),
                            nonNull(a.getCo2eKg())
                    );
                })
                .toList();

        List<MonthlyRow> monthlyRows = buildMonthlyRows(orgActivities, analytics.from(), analytics.to(), totalOrgEmissions);

        String periodLabel = analytics.period() + " (" + analytics.from() + " to " + analytics.to() + ")";

        return new OrganizationReport(
                "Carbon Tracker — Organization Emission Report",
                "Workforce Carbon Footprint & Employee Emission Breakdown",
                org.getId(),
                org.getOrganizationName(),
                org.getEmail(),
                org.getIndustry(),
                org.getStatus() != null ? org.getStatus().name() : "ACTIVE",
                org.getContactEmail(),
                org.getContactPhone(),
                joinLocation(org.getCity(), org.getStateProvince(), org.getCountry()),
                analytics.from(),
                analytics.to(),
                periodLabel,
                LocalDateTime.now(),
                analytics.totalEmployees(),
                analytics.activeEmployees(),
                orgActivities.size(),
                totalOrgEmissions,
                avgPerEmployee,
                analytics.highestEmissionEmployee() != null ? analytics.highestEmissionEmployee().name() : null,
                analytics.highestEmissionEmployee() != null ? analytics.highestEmissionEmployee().totalEmissionsKg() : null,
                analytics.lowestEmissionEmployee() != null ? analytics.lowestEmissionEmployee().name() : null,
                analytics.lowestEmissionEmployee() != null ? analytics.lowestEmissionEmployee().totalEmissionsKg() : null,
                highestCat != null ? highestCat.displayName() : "None",
                highestCat != null ? highestCat.totalCo2Kg() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                categoryRows,
                employeeRows,
                activityRows,
                monthlyRows
        );
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private List<ActivityLog> loadUserActivities(Long userId, LocalDate from, LocalDate to, String category) {
        if (from != null && to != null && category != null) {
            return activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                    userId, category, from, to);
        }
        if (from != null && to != null) {
            return activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, from, to);
        }
        if (from != null) {
            return activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                    userId, from, LocalDate.now());
        }
        if (to != null) {
            List<ActivityLog> all = category != null
                    ? activityRepository.findAllByUserIdAndCategoryIgnoreCaseOrderByLogDateDescCreatedAtDesc(userId, category)
                    : activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(userId);
            return all.stream()
                    .filter(a -> a.getLogDate() != null && !a.getLogDate().isAfter(to))
                    .toList();
        }
        if (category != null) {
            return activityRepository.findAllByUserIdAndCategoryIgnoreCaseOrderByLogDateDescCreatedAtDesc(userId, category);
        }
        return activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(userId);
    }

    private List<CategoryRow> buildCategoryRowsFromActivities(
            List<ActivityLog> activities, BigDecimal totalEmissions, List<String> requiredCategories) {
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String req : requiredCategories) {
            sums.put(req, BigDecimal.ZERO);
            counts.put(req, 0L);
        }
        for (ActivityLog a : activities) {
            String cat = safeUpper(a.getCategory());
            sums.merge(cat, nonNull(a.getCo2eKg()), BigDecimal::add);
            counts.merge(cat, 1L, Long::sum);
        }
        List<CategoryRow> rows = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : sums.entrySet()) {
            String cat = entry.getKey();
            BigDecimal catTotal = entry.getValue().setScale(2, RoundingMode.HALF_UP);
            long count = counts.getOrDefault(cat, 0L);
            double share = totalEmissions.compareTo(BigDecimal.ZERO) > 0
                    ? catTotal.multiply(BigDecimal.valueOf(100))
                        .divide(totalEmissions, 1, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            BigDecimal avg = count > 0
                    ? catTotal.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            rows.add(new CategoryRow(cat, categoryDisplayName(cat), count, catTotal, share, avg));
        }
        return rows;
    }

    private List<MonthlyRow> buildMonthlyRows(
            List<ActivityLog> activities, LocalDate from, LocalDate to, BigDecimal grandTotal) {
        Map<YearMonth, BigDecimal> monthTotals = new LinkedHashMap<>();
        Map<YearMonth, Long> monthCounts = new LinkedHashMap<>();

        if (from != null && to != null && !from.isAfter(to)) {
            YearMonth start = YearMonth.from(from);
            YearMonth end = YearMonth.from(to);
            // Cap gap-filling to 60 months so extremely wide historical ranges stay concise
            if (start.until(end, java.time.temporal.ChronoUnit.MONTHS) <= 60) {
                for (YearMonth ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
                    monthTotals.put(ym, BigDecimal.ZERO);
                    monthCounts.put(ym, 0L);
                }
            }
        }

        for (ActivityLog a : activities) {
            if (a.getLogDate() == null) continue;
            YearMonth ym = YearMonth.from(a.getLogDate());
            monthTotals.merge(ym, nonNull(a.getCo2eKg()), BigDecimal::add);
            monthCounts.merge(ym, 1L, Long::sum);
        }

        List<YearMonth> sortedMonths = new ArrayList<>(monthTotals.keySet());
        Collections.sort(sortedMonths);

        List<MonthlyRow> rows = new ArrayList<>();
        BigDecimal previous = null;
        for (YearMonth ym : sortedMonths) {
            BigDecimal total = monthTotals.getOrDefault(ym, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            long count = monthCounts.getOrDefault(ym, 0L);
            double share = grandTotal.compareTo(BigDecimal.ZERO) > 0
                    ? total.multiply(BigDecimal.valueOf(100))
                        .divide(grandTotal, 1, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            BigDecimal momKg = previous != null ? total.subtract(previous).setScale(2, RoundingMode.HALF_UP) : null;
            Double momPct = (previous != null && previous.compareTo(BigDecimal.ZERO) > 0)
                    ? total.subtract(previous)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(previous, 1, RoundingMode.HALF_UP).doubleValue()
                    : null;
            rows.add(new MonthlyRow(ym, count, total, share, momKg, momPct));
            previous = total;
        }
        return rows;
    }

    private LocalDate[] resolveEffectiveDates(LocalDate requestedFrom, LocalDate requestedTo, List<ActivityLog> logs) {
        if (requestedFrom != null && requestedTo != null) {
            return new LocalDate[]{requestedFrom, requestedTo};
        }
        LocalDate minDate = logs.stream().map(ActivityLog::getLogDate).filter(Objects::nonNull)
                .min(LocalDate::compareTo).orElse(null);
        LocalDate maxDate = logs.stream().map(ActivityLog::getLogDate).filter(Objects::nonNull)
                .max(LocalDate::compareTo).orElse(null);

        LocalDate from = requestedFrom != null ? requestedFrom : (minDate != null ? minDate : LocalDate.now());
        LocalDate to = requestedTo != null ? requestedTo : (maxDate != null ? maxDate : LocalDate.now());
        return new LocalDate[]{from, to};
    }

    private void validateOptionalRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Report start date must not be after end date");
        }
    }

    private String normalizeCategoryFilter(String category) {
        if (category == null || category.isBlank() || "ALL".equalsIgnoreCase(category.trim())) {
            return null;
        }
        return category.trim().toUpperCase();
    }

    private String formatPeriodLabel(LocalDate from, LocalDate to, boolean allTime) {
        if (allTime) {
            return "All Dates (" + from + " to " + to + ")";
        }
        return from + " to " + to;
    }

    private BigDecimal sumActivities(List<ActivityLog> activities) {
        return activities.stream()
                .map(ActivityLog::getCo2eKg)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal nonNull(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String safeUpper(String s) {
        return (s == null || s.isBlank()) ? "OTHER" : s.trim().toUpperCase();
    }

    static String formatActivityName(String activityType) {
        if (activityType == null || activityType.isBlank()) {
            return "Unspecified Activity";
        }
        String mapped = ACTIVITY_DISPLAY_NAMES.get(activityType.trim().toLowerCase());
        if (mapped != null) {
            return mapped;
        }
        String[] parts = activityType.trim().split("[_\\s]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1).toLowerCase());
        }
        return sb.length() > 0 ? sb.toString() : activityType;
    }

    static String categoryDisplayName(String category) {
        if (category == null || category.isBlank()) return "Other";
        return switch (category.trim().toUpperCase()) {
            case "TRANSPORTATION" -> "Transportation";
            case "ENERGY" -> "Electricity & Home Energy";
            case "FOOD" -> "Food & Diet";
            case "SHOPPING" -> "Shopping & Goods";
            case "WASTE" -> "Waste & Recycling";
            default -> formatActivityName(category);
        };
    }

    private String joinLocation(String city, String state, String country) {
        List<String> parts = new ArrayList<>();
        if (city != null && !city.isBlank()) parts.add(city.trim());
        if (state != null && !state.isBlank()) parts.add(state.trim());
        if (country != null && !country.isBlank()) parts.add(country.trim());
        return parts.isEmpty() ? null : String.join(", ", parts);
    }
}
