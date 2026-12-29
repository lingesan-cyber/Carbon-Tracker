package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrganizationAnalyticsService {

    private static final List<String> REQUIRED_CATEGORIES =
            List.of("TRANSPORTATION", "ENERGY", "FOOD", "SHOPPING", "WASTE");

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationEmployeeRepository employeeRepository;
    private final ActivityLogRepository activityRepository;

    public OrganizationAnalyticsService(
            OrganizationAuthService organizationAuthService,
            OrganizationEmployeeRepository employeeRepository,
            ActivityLogRepository activityRepository) {
        this.organizationAuthService = organizationAuthService;
        this.employeeRepository = employeeRepository;
        this.activityRepository = activityRepository;
    }

    @Transactional(readOnly = true)
    public OrganizationAnalyticsResponse getAnalytics(
            String orgEmail,
            String period,
            LocalDate requestedFrom,
            LocalDate requestedTo,
            Long employeeUserId) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        return getAnalyticsForOrganization(org, period, requestedFrom, requestedTo, employeeUserId);
    }

    @Transactional(readOnly = true)
    public OrganizationAnalyticsResponse getAnalyticsForOrganization(
            Organization org,
            String period,
            LocalDate requestedFrom,
            LocalDate requestedTo,
            Long employeeUserId) {

        String resolvedPeriod = (period == null || period.isBlank())
                ? (requestedFrom != null && requestedTo != null ? "CUSTOM" : "MONTHLY")
                : period.trim().toUpperCase();

        LocalDate today = LocalDate.now();
        LocalDate to = requestedTo != null ? requestedTo : today;
        LocalDate from;

        if (requestedFrom != null) {
            from = requestedFrom;
        } else {
            from = switch (resolvedPeriod) {
                case "WEEKLY" -> to.minusDays(6);
                case "YEARLY" -> to.minusMonths(11).withDayOfMonth(1);
                case "MONTHLY" -> to.minusDays(29);
                default -> to.minusDays(29);
            };
        }

        if (from.isAfter(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Analytics start date must not be after end date");
        }

        List<OrganizationEmployee> allOrgEmployees = employeeRepository.findAllByOrganizationId(org.getId());

        // Enforce strict organization ownership if a specific employee is selected
        if (employeeUserId != null) {
            boolean belongsToOrg = allOrgEmployees.stream()
                    .anyMatch(oe -> oe.getUser().getId().equals(employeeUserId));
            if (!belongsToOrg) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN, "Selected employee does not belong to your organization");
            }
        }

        // Filter target employee list for rows & KPIs
        List<OrganizationEmployee> targetEmployees = employeeUserId != null
                ? allOrgEmployees.stream().filter(oe -> oe.getUser().getId().equals(employeeUserId)).toList()
                : allOrgEmployees;

        // Aggregate category totals per employee strictly scoped to organization_employees
        List<Object[]> rawRows = activityRepository.sumOrganizationEmployeeCategoryCo2eBetween(
                org.getId(), from, to, employeeUserId);

        Map<Long, Map<String, BigDecimal>> employeeCategoryMap = new HashMap<>();
        Map<String, BigDecimal> orgCategoryTotals = new LinkedHashMap<>();
        REQUIRED_CATEGORIES.forEach(c -> orgCategoryTotals.put(c, BigDecimal.ZERO));

        for (Object[] row : rawRows) {
            Long uid = (Long) row[0];
            String category = row[1] != null ? row[1].toString().toUpperCase() : "OTHER";
            BigDecimal amount = row[2] != null ? (BigDecimal) row[2] : BigDecimal.ZERO;

            employeeCategoryMap
                    .computeIfAbsent(uid, k -> new HashMap<>())
                    .merge(category, amount, BigDecimal::add);

            orgCategoryTotals.merge(category, amount, BigDecimal::add);
        }

        BigDecimal totalOrgEmissions = targetEmployees.stream()
                .map(oe -> employeeCategoryMap.getOrDefault(oe.getUser().getId(), Map.of())
                        .values()
                        .stream()
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        long totalEmployeeCount = allOrgEmployees.size();
        long activeEmployeeCount = allOrgEmployees.stream().filter(oe -> oe.getUser().isActive()).count();

        int divisor = targetEmployees.size();
        BigDecimal avgPerEmployee = divisor > 0
                ? totalOrgEmissions.divide(BigDecimal.valueOf(divisor), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        List<OrganizationEmployeeEmissionRow> employeeRows = new ArrayList<>();
        for (OrganizationEmployee oe : targetEmployees) {
            Long uid = oe.getUser().getId();
            Map<String, BigDecimal> catMap = employeeCategoryMap.getOrDefault(uid, Map.of());

            BigDecimal transport = catMap.getOrDefault("TRANSPORTATION", BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal electricity = catMap.getOrDefault("ENERGY", BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal food = catMap.getOrDefault("FOOD", BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal shopping = catMap.getOrDefault("SHOPPING", BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal waste = catMap.getOrDefault("WASTE", BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            BigDecimal empTotal = catMap.values().stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);

            double contribution = totalOrgEmissions.compareTo(BigDecimal.ZERO) > 0
                    ? empTotal.multiply(BigDecimal.valueOf(100))
                        .divide(totalOrgEmissions, 1, RoundingMode.HALF_UP)
                        .doubleValue()
                    : 0.0;

            employeeRows.add(new OrganizationEmployeeEmissionRow(
                    uid,
                    oe.getEmployeeCode(),
                    oe.getDepartment(),
                    oe.getUser().getName(),
                    oe.getUser().getEmail(),
                    oe.getUser().isActive(),
                    empTotal,
                    transport,
                    electricity,
                    food,
                    shopping,
                    waste,
                    contribution
            ));
        }

        // Sort employees highest emissions first
        employeeRows.sort(Comparator.comparing(OrganizationEmployeeEmissionRow::totalEmissionsKg).reversed()
                .thenComparing(OrganizationEmployeeEmissionRow::name));

        EmployeeEmissionHighlight highestEmployee = employeeRows.isEmpty()
                ? null
                : new EmployeeEmissionHighlight(
                        employeeRows.get(0).userId(),
                        employeeRows.get(0).name(),
                        employeeRows.get(0).email(),
                        employeeRows.get(0).totalEmissionsKg()
                );

        OrganizationEmployeeEmissionRow lowestRow = employeeRows.isEmpty()
                ? null
                : employeeRows.stream()
                        .min(Comparator.comparing(OrganizationEmployeeEmissionRow::totalEmissionsKg)
                                .thenComparing(OrganizationEmployeeEmissionRow::name))
                        .orElse(null);

        EmployeeEmissionHighlight lowestEmployee = lowestRow == null
                ? null
                : new EmployeeEmissionHighlight(
                        lowestRow.userId(),
                        lowestRow.name(),
                        lowestRow.email(),
                        lowestRow.totalEmissionsKg()
                );

        // Daily, weekly, monthly trend series strictly scoped to this organization
        Map<LocalDate, BigDecimal> dailyTotals = activityRepository
                .aggregateDailyByOrganizationAndLogDateBetween(org.getId(), from, to, employeeUserId)
                .stream()
                .collect(Collectors.toMap(DailyEmissionResponse::date, DailyEmissionResponse::totalCo2Kg));

        List<DailyEmissionResponse> dailyTrends = buildDaily(from, to, dailyTotals);
        List<WeeklyEmissionResponse> weeklyTrends = buildWeekly(from, to, dailyTotals);
        List<MonthlyEmissionResponse> monthlyTrends = buildMonthly(from, to, dailyTotals);

        List<CategoryEmissionResponse> categoryBreakdown = orgCategoryTotals.entrySet().stream()
                .map(e -> new CategoryEmissionResponse(e.getKey(), e.getValue().setScale(2, RoundingMode.HALF_UP)))
                .toList();

        return new OrganizationAnalyticsResponse(
                org.getId(),
                org.getOrganizationName(),
                from,
                to,
                resolvedPeriod,
                employeeUserId,
                totalEmployeeCount,
                activeEmployeeCount,
                totalOrgEmissions,
                avgPerEmployee,
                highestEmployee,
                lowestEmployee,
                dailyTrends,
                weeklyTrends,
                monthlyTrends,
                categoryBreakdown,
                employeeRows
        );
    }

    private List<DailyEmissionResponse> buildDaily(
            LocalDate from, LocalDate to, Map<LocalDate, BigDecimal> dailyTotals) {
        List<DailyEmissionResponse> result = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            result.add(new DailyEmissionResponse(date, dailyTotals.getOrDefault(date, BigDecimal.ZERO)));
        }
        return result;
    }

    private List<WeeklyEmissionResponse> buildWeekly(
            LocalDate from, LocalDate to, Map<LocalDate, BigDecimal> dailyTotals) {
        LocalDate firstWeek = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate lastWeek = to.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<WeeklyEmissionResponse> result = new ArrayList<>();
        for (LocalDate week = firstWeek; !week.isAfter(lastWeek); week = week.plusWeeks(1)) {
            BigDecimal total = sumRange(dailyTotals, week, week.plusDays(6));
            result.add(new WeeklyEmissionResponse(week, total));
        }
        return result;
    }

    private List<MonthlyEmissionResponse> buildMonthly(
            LocalDate from, LocalDate to, Map<LocalDate, BigDecimal> dailyTotals) {
        YearMonth firstMonth = YearMonth.from(from);
        YearMonth lastMonth = YearMonth.from(to);
        List<MonthlyEmissionResponse> result = new ArrayList<>();
        for (YearMonth month = firstMonth; !month.isAfter(lastMonth); month = month.plusMonths(1)) {
            result.add(new MonthlyEmissionResponse(
                    month, sumRange(dailyTotals, month.atDay(1), month.atEndOfMonth())));
        }
        return result;
    }

    private BigDecimal sumRange(Map<LocalDate, BigDecimal> dailyTotals, LocalDate from, LocalDate to) {
        return dailyTotals.entrySet().stream()
                .filter(entry -> !entry.getKey().isBefore(from) && !entry.getKey().isAfter(to))
                .map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
