package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.DailyEmissionResponse;
import com.carbon.carbondet.dto.EmployeeEmissionHighlight;
import com.carbon.carbondet.dto.OrganizationAnalyticsResponse;
import com.carbon.carbondet.dto.OrganizationEmployeeResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.enums.OrganizationChatbotIntent;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Builds strict, organization-isolated, PII-safe PostgreSQL context for the Organization AI Assistant.
 * Resolves the organization strictly from the authenticated email and verifies ACTIVE + APPROVED status.
 * Never includes passwords, tokens, or email addresses inside <verified_organization_data>.
 */
@Service
public class OrganizationChatbotContextService {

    public record OrgContextResult(
            boolean success,
            String contextText,
            int matchingRecordCount,
            String errorCode
    ) {}

    private static final Logger log = LoggerFactory.getLogger(OrganizationChatbotContextService.class);
    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final LocalDate ALL_TIME_FROM = LocalDate.of(1970, 1, 1);
    private static final LocalDate ALL_TIME_TO = LocalDate.of(2100, 12, 31);
    private static final int MAX_RANGE_LOGS = 50;
    private static final int MAX_MATCHING_ACTIVITY_LOGS = 40;
    private static final int MAX_RECENT_LOGS = 15;
    private static final int MAX_LATEST_EMPLOYEES = 5;
    private static final int MAX_GOAL_ROWS = 10;

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationEmployeeService organizationEmployeeService;
    private final OrganizationEmployeeRepository organizationEmployeeRepository;
    private final OrganizationAnalyticsService organizationAnalyticsService;
    private final ActivityLogRepository activityLogRepository;
    private final GoalRepository goalRepository;
    private final Clock clock;

    @Autowired
    public OrganizationChatbotContextService(
            OrganizationAuthService organizationAuthService,
            OrganizationEmployeeService organizationEmployeeService,
            OrganizationEmployeeRepository organizationEmployeeRepository,
            OrganizationAnalyticsService organizationAnalyticsService,
            ActivityLogRepository activityLogRepository,
            GoalRepository goalRepository) {
        this(
                organizationAuthService,
                organizationEmployeeService,
                organizationEmployeeRepository,
                organizationAnalyticsService,
                activityLogRepository,
                goalRepository,
                Clock.systemDefaultZone()
        );
    }

    public OrganizationChatbotContextService(
            OrganizationAuthService organizationAuthService,
            OrganizationEmployeeService organizationEmployeeService,
            OrganizationEmployeeRepository organizationEmployeeRepository,
            OrganizationAnalyticsService organizationAnalyticsService,
            ActivityLogRepository activityLogRepository,
            GoalRepository goalRepository,
            Clock clock) {
        this.organizationAuthService = organizationAuthService;
        this.organizationEmployeeService = organizationEmployeeService;
        this.organizationEmployeeRepository = organizationEmployeeRepository;
        this.organizationAnalyticsService = organizationAnalyticsService;
        this.activityLogRepository = activityLogRepository;
        this.goalRepository = goalRepository;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    @Transactional(readOnly = true)
    public OrgContextResult buildOrganizationContext(
            String authenticatedEmail,
            OrganizationChatbotIntent intent,
            ParsedQuery query) {
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            return new OrgContextResult(false, null, 0, "DATA_RETRIEVAL_FAILED");
        }
        try {
            Organization org = organizationAuthService.getCurrentOrganization(authenticatedEmail);
            if (org == null
                    || org.getStatus() != OrganizationStatus.ACTIVE
                    || org.getVerificationStatus() != OrganizationVerificationStatus.APPROVED) {
                return new OrgContextResult(false, null, 0, "ORGANIZATION_NOT_ACTIVE");
            }

            LocalDate today = LocalDate.now(clock);
            YearMonth currentMonth = YearMonth.from(today);
            YearMonth previousMonth = currentMonth.minusMonths(1);
            LocalDate curStart = currentMonth.atDay(1);
            LocalDate prevStart = previousMonth.atDay(1);
            LocalDate prevEnd = previousMonth.atEndOfMonth();
            LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

            List<OrganizationEmployeeResponse> employees =
                    organizationEmployeeService.listEmployees(authenticatedEmail, "", null);
            if (employees == null) {
                employees = List.of();
            }

            long totalEmployees = employees.size();
            long activeEmployees = employees.stream().filter(OrganizationEmployeeResponse::active).count();
            long inactiveEmployees = Math.max(0L, totalEmployees - activeEmployees);
            long joinedThisMonth = employees.stream()
                    .filter(e -> isInYearMonth(e.createdAt(), currentMonth))
                    .count();
            long employeesWithActivities =
                    activityLogRepository.countDistinctUsersWithActivitiesByOrganizationId(org.getId());

            List<Object[]> allTimeRaw = activityLogRepository.sumOrganizationEmployeeCategoryCo2eBetween(
                    org.getId(), ALL_TIME_FROM, ALL_TIME_TO, null);
            long totalLoggedActivities = activityLogRepository.countByOrganizationIdAndLogDateBetween(
                    org.getId(), ALL_TIME_FROM, ALL_TIME_TO);

            Map<String, BigDecimal> allTimeCategoryTotals = new LinkedHashMap<>();
            Map<Long, BigDecimal> allTimeEmployeeTotals = new HashMap<>();
            BigDecimal allTimeTotalKg = BigDecimal.ZERO;
            for (Object[] row : allTimeRaw) {
                Long uid = (Long) row[0];
                String cat = row[1] != null ? row[1].toString().toUpperCase(Locale.ROOT) : "OTHER";
                BigDecimal amount = row[2] != null ? (BigDecimal) row[2] : BigDecimal.ZERO;
                allTimeCategoryTotals.merge(cat, amount, BigDecimal::add);
                allTimeEmployeeTotals.merge(uid, amount, BigDecimal::add);
                allTimeTotalKg = allTimeTotalKg.add(amount);
            }
            allTimeTotalKg = safeScale(allTimeTotalKg, 2);
            BigDecimal allTimeTonnes = allTimeTotalKg.divide(THOUSAND, 4, RoundingMode.HALF_UP);

            OrganizationAnalyticsResponse thisMonthAnalytics = organizationAnalyticsService.getAnalyticsForOrganization(
                    org, "CUSTOM", curStart, today, null);
            OrganizationAnalyticsResponse prevMonthAnalytics = organizationAnalyticsService.getAnalyticsForOrganization(
                    org, "CUSTOM", prevStart, prevEnd, null);

            BigDecimal thisMonthKg = safeScale(
                    thisMonthAnalytics != null ? thisMonthAnalytics.totalEmissionsKg() : BigDecimal.ZERO, 2);
            BigDecimal prevMonthKg = safeScale(
                    prevMonthAnalytics != null ? prevMonthAnalytics.totalEmissionsKg() : BigDecimal.ZERO, 2);
            BigDecimal avgPerEmployeeThisMonth = safeScale(
                    thisMonthAnalytics != null ? thisMonthAnalytics.averageEmissionsPerEmployeeKg() : BigDecimal.ZERO, 2);
            BigDecimal avgPerEmployeeAllTime = totalEmployees > 0
                    ? allTimeTotalKg.divide(BigDecimal.valueOf(totalEmployees), 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            BigDecimal thisWeekKg = sumDailyResponses(
                    activityLogRepository.aggregateDailyByOrganizationAndLogDateBetween(org.getId(), weekStart, today, null));
            BigDecimal todayKg = sumDailyResponses(
                    activityLogRepository.aggregateDailyByOrganizationAndLogDateBetween(org.getId(), today, today, null));

            StringBuilder sb = new StringBuilder();
            sb.append("<verified_organization_data>\n");
            sb.append("CURRENT_DATE: ").append(today).append("\n");
            appendQueryFilters(sb, query);

            appendOrganizationProfileSection(sb, org);
            appendEmployeeStatsSection(sb, totalEmployees, activeEmployees, inactiveEmployees,
                    joinedThisMonth, employeesWithActivities, employees);
            appendEmissionSummarySection(sb, org.getId(), totalLoggedActivities, allTimeTotalKg, allTimeTonnes,
                    avgPerEmployeeAllTime, todayKg, thisWeekKg, thisMonthKg, avgPerEmployeeThisMonth,
                    prevMonthKg, allTimeCategoryTotals, employees, allTimeEmployeeTotals, thisMonthAnalytics);

            int matchingRecordCount = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, totalLoggedActivities));
            if (intent == OrganizationChatbotIntent.ORG_EMPLOYEE_STATS) {
                matchingRecordCount = (int) Math.min(Integer.MAX_VALUE, totalEmployees);
            }

            if (query != null && query.hasSpecificDates()) {
                matchingRecordCount = appendDateSpecificBreakdown(sb, org.getId(), query);
            } else if (query != null && query.hasDateRange()) {
                matchingRecordCount = appendRangeSummary(sb, org, query);
            } else if (query != null && (query.hasCategories() || query.hasActivityKeywords())) {
                matchingRecordCount = appendMatchingActivitySummary(sb, org.getId(), query);
            }

            if (intent == OrganizationChatbotIntent.ORG_ACTIVITY_RECORDS
                    || intent == OrganizationChatbotIntent.ORG_EMISSION_ANALYTICS) {
                appendRecentDailyTotals(sb, org.getId(), today);
                appendRecentOrgActivityLogs(sb, org.getId());
            }

            if (intent == OrganizationChatbotIntent.ORG_COMPARISON
                    || intent == OrganizationChatbotIntent.ORG_EMISSION_ANALYTICS) {
                appendMonthAndCategoryComparison(sb, currentMonth, previousMonth,
                        prevMonthKg, thisMonthKg, prevMonthAnalytics, thisMonthAnalytics,
                        allTimeCategoryTotals, intent, query);
            }

            if (intent == OrganizationChatbotIntent.ORG_GOAL_ANALYTICS
                    || intent == OrganizationChatbotIntent.ORG_EMISSION_ANALYTICS) {
                int goalCount = appendOrgEmployeeGoalsSection(sb, org.getId());
                if (intent == OrganizationChatbotIntent.ORG_GOAL_ANALYTICS) {
                    matchingRecordCount = goalCount;
                }
            }

            sb.append("</verified_organization_data>");
            return new OrgContextResult(true, sb.toString(), matchingRecordCount, null);
        } catch (Exception ex) {
            log.error("Failed to retrieve organization chatbot context for intent={} errorType={}",
                    intent, ex.getClass().getSimpleName());
            return new OrgContextResult(false, null, 0, "DATA_RETRIEVAL_FAILED");
        }
    }

    @Transactional(readOnly = true)
    public List<String> buildContextualSuggestions(String authenticatedEmail) {
        List<String> suggestions = new ArrayList<>(List.of(
                "What are our total organization emissions?",
                "How many active and inactive employees do we have?",
                "Compare this month's emissions with last month.",
                "Which employee has the highest emissions?",
                "Summarize our employees' sustainability goals.",
                "What is our organization verification status?"
        ));
        if (authenticatedEmail == null || authenticatedEmail.isBlank()) {
            return suggestions;
        }
        try {
            Organization org = organizationAuthService.getCurrentOrganization(authenticatedEmail);
            if (org != null && org.getStatus() == OrganizationStatus.ACTIVE) {
                long empCount = organizationEmployeeRepository.countByOrganizationId(org.getId());
                if (empCount == 0) {
                    suggestions.set(1, "How do I add employees to our organization?");
                }
            }
        } catch (Exception ignored) {
            // Fall back to default organization suggestions
        }
        return suggestions;
    }

    private void appendOrganizationProfileSection(StringBuilder sb, Organization org) {
        sb.append("ORGANIZATION_PROFILE:\n");
        sb.append("  organization_name: ").append(sanitizeText(org.getOrganizationName())).append("\n");
        if (org.getLegalOrganizationName() != null && !org.getLegalOrganizationName().isBlank()) {
            sb.append("  legal_organization_name: ").append(sanitizeText(org.getLegalOrganizationName())).append("\n");
        }
        sb.append("  account_status: ").append(org.getStatus() != null ? org.getStatus().name() : "UNKNOWN").append("\n");
        sb.append("  verification_status: ").append(
                org.getVerificationStatus() != null ? org.getVerificationStatus().name() : "APPROVED").append("\n");
        sb.append("  registered_at: ").append(org.getCreatedAt() != null ? org.getCreatedAt().toString() : "UNKNOWN").append("\n");
        if (org.getIndustry() != null && !org.getIndustry().isBlank()) {
            sb.append("  industry: ").append(sanitizeText(org.getIndustry())).append("\n");
        }
        if (org.getOrganizationType() != null && !org.getOrganizationType().isBlank()) {
            sb.append("  organization_type: ").append(sanitizeText(org.getOrganizationType())).append("\n");
        }
        if (org.getOrganizationSize() != null && !org.getOrganizationSize().isBlank()) {
            sb.append("  organization_size: ").append(sanitizeText(org.getOrganizationSize())).append("\n");
        }
    }

    private void appendEmployeeStatsSection(
            StringBuilder sb,
            long totalEmployees,
            long activeEmployees,
            long inactiveEmployees,
            long joinedThisMonth,
            long employeesWithActivities,
            List<OrganizationEmployeeResponse> employees) {
        sb.append("EMPLOYEE_SUMMARY:\n");
        sb.append("  total_employees: ").append(totalEmployees).append("\n");
        sb.append("  active_employees: ").append(activeEmployees).append("\n");
        sb.append("  inactive_employees: ").append(inactiveEmployees).append("\n");
        sb.append("  employees_joined_this_month: ").append(joinedThisMonth).append("\n");
        sb.append("  employees_with_logged_activities: ").append(employeesWithActivities).append("\n");

        if (employees.isEmpty()) {
            sb.append("  latest_employees: NONE (0 employees registered)\n");
        } else {
            sb.append("  latest_employees (up to ").append(MAX_LATEST_EMPLOYEES).append(", newest first, PII-safe):\n");
            for (OrganizationEmployeeResponse emp : employees.stream().limit(MAX_LATEST_EMPLOYEES).toList()) {
                String dept = emp.department() != null && !emp.department().isBlank()
                        ? sanitizeText(emp.department()) : "Unassigned";
                String statusLabel = emp.active() ? "ACTIVE" : "INACTIVE";
                sb.append("    - ").append(sanitizeText(emp.name()))
                        .append(" | department: ").append(dept)
                        .append(" | status: ").append(statusLabel)
                        .append(" | total_activities: ").append(emp.totalActivities())
                        .append(" | all_time_emissions_kg: ").append(safeScale(emp.totalEmissionsKg(), 2))
                        .append("\n");
            }
        }
    }

    private void appendEmissionSummarySection(
            StringBuilder sb,
            Long orgId,
            long totalLoggedActivities,
            BigDecimal allTimeTotalKg,
            BigDecimal allTimeTonnes,
            BigDecimal avgPerEmployeeAllTime,
            BigDecimal todayKg,
            BigDecimal thisWeekKg,
            BigDecimal thisMonthKg,
            BigDecimal avgPerEmployeeThisMonth,
            BigDecimal prevMonthKg,
            Map<String, BigDecimal> allTimeCategoryTotals,
            List<OrganizationEmployeeResponse> employees,
            Map<Long, BigDecimal> allTimeEmployeeTotals,
            OrganizationAnalyticsResponse thisMonthAnalytics) {
        sb.append("ORG_EMISSION_SUMMARY:\n");
        sb.append("  total_logged_activities: ").append(totalLoggedActivities).append("\n");
        sb.append("  all_time_total_emission_kg_co2e: ").append(allTimeTotalKg).append("\n");
        sb.append("  all_time_total_emission_tonnes_co2e: ").append(allTimeTonnes).append("\n");
        sb.append("  all_time_average_per_employee_kg_co2e: ").append(avgPerEmployeeAllTime).append("\n");
        sb.append("  today_emission_kg_co2e: ").append(todayKg).append("\n");
        sb.append("  this_week_emission_kg_co2e: ").append(thisWeekKg).append("\n");
        sb.append("  this_month_emission_kg_co2e: ").append(thisMonthKg).append("\n");
        sb.append("  this_month_average_per_employee_kg_co2e: ").append(avgPerEmployeeThisMonth).append("\n");
        sb.append("  previous_month_emission_kg_co2e: ").append(prevMonthKg).append("\n");

        if (!allTimeCategoryTotals.isEmpty()) {
            List<Map.Entry<String, BigDecimal>> sortedCats = allTimeCategoryTotals.entrySet().stream()
                    .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                    .toList();
            sb.append("CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E:\n");
            for (Map.Entry<String, BigDecimal> entry : sortedCats) {
                sb.append("  - ").append(entry.getKey()).append(": ")
                        .append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n");
            }
            sb.append("  highest_emission_category: ").append(sortedCats.get(0).getKey())
                    .append(" (").append(safeScale(sortedCats.get(0).getValue(), 2)).append(" kg CO2e)\n");
        } else {
            sb.append("CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E: NONE (0 recorded activities)\n");
        }

        OrganizationEmployeeResponse highestAllTimeEmp = employees.stream()
                .max(Comparator.comparing((OrganizationEmployeeResponse e) ->
                                allTimeEmployeeTotals.getOrDefault(e.userId(), e.totalEmissionsKg() != null ? e.totalEmissionsKg() : BigDecimal.ZERO))
                        .thenComparing(OrganizationEmployeeResponse::name, Comparator.reverseOrder()))
                .orElse(null);

        if (highestAllTimeEmp != null) {
            BigDecimal empAllTimeKg = safeScale(
                    allTimeEmployeeTotals.getOrDefault(highestAllTimeEmp.userId(), highestAllTimeEmp.totalEmissionsKg()), 2);
            String dept = highestAllTimeEmp.department() != null && !highestAllTimeEmp.department().isBlank()
                    ? sanitizeText(highestAllTimeEmp.department()) : "Unassigned";
            sb.append("  highest_emitting_employee_all_time: ").append(sanitizeText(highestAllTimeEmp.name()))
                    .append(" (department: ").append(dept)
                    .append(", ").append(empAllTimeKg).append(" kg CO2e)\n");
        } else {
            sb.append("  highest_emitting_employee_all_time: NONE\n");
        }

        EmployeeEmissionHighlight thisMonthTop = thisMonthAnalytics != null ? thisMonthAnalytics.highestEmissionEmployee() : null;
        if (thisMonthTop != null) {
            sb.append("  highest_emitting_employee_this_month: ").append(sanitizeText(thisMonthTop.name()))
                    .append(" (").append(safeScale(thisMonthTop.totalEmissionsKg(), 2)).append(" kg CO2e)\n");
        }

        OrganizationEmployeeResponse mostActiveEmp = employees.stream()
                .filter(e -> e.totalActivities() > 0)
                .max(Comparator.comparingLong(OrganizationEmployeeResponse::totalActivities)
                        .thenComparing(OrganizationEmployeeResponse::name, Comparator.reverseOrder()))
                .orElse(null);
        if (mostActiveEmp != null) {
            sb.append("  most_active_employee: ").append(sanitizeText(mostActiveEmp.name()))
                    .append(" (").append(mostActiveEmp.totalActivities()).append(" activities, ")
                    .append(safeScale(mostActiveEmp.totalEmissionsKg(), 2)).append(" kg CO2e)\n");
        } else {
            sb.append("  most_active_employee: NONE\n");
        }
    }

    private int appendDateSpecificBreakdown(StringBuilder sb, Long orgId, ParsedQuery query) {
        List<LocalDate> requestedDates = query.requestedDates().stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        if (requestedDates.isEmpty()) {
            return 0;
        }
        LocalDate minDate = requestedDates.get(0);
        LocalDate maxDate = requestedDates.get(requestedDates.size() - 1);
        List<ActivityLog> fetched = activityLogRepository.findAllByOrganizationIdAndLogDateBetween(orgId, minDate, maxDate);
        List<ActivityLog> filtered = filterActivities(fetched, query);

        Map<LocalDate, List<ActivityLog>> byDate = new HashMap<>();
        for (ActivityLog item : filtered) {
            if (item.getLogDate() != null) {
                byDate.computeIfAbsent(item.getLogDate(), d -> new ArrayList<>()).add(item);
            }
        }

        int totalMatching = 0;
        sb.append("DATE_SPECIFIC_BREAKDOWN:\n");
        for (LocalDate date : requestedDates) {
            List<ActivityLog> dateLogs = byDate.getOrDefault(date, List.of());
            totalMatching += dateLogs.size();
            if (dateLogs.isEmpty()) {
                sb.append("  - ").append(date).append(": total_kg_co2e=0.00 | matching_records=0")
                        .append(" | NONE (0 matching records found for this date)\n");
            } else {
                BigDecimal dateTotal = sumCo2(dateLogs);
                sb.append("  - ").append(date).append(": total_kg_co2e=").append(safeScale(dateTotal, 2))
                        .append(" | matching_records=").append(dateLogs.size()).append("\n");
                for (ActivityLog item : dateLogs) {
                    sb.append("    * ").append(formatActivityLogLine(item)).append("\n");
                }
            }
        }
        return totalMatching;
    }

    private int appendRangeSummary(StringBuilder sb, Organization org, ParsedQuery query) {
        LocalDate from = query.rangeFrom();
        LocalDate to = query.rangeTo();
        if (from.isAfter(to)) {
            LocalDate tmp = from;
            from = to;
            to = tmp;
        }

        List<ActivityLog> fetched = activityLogRepository.findAllByOrganizationIdAndLogDateBetween(org.getId(), from, to);
        List<ActivityLog> filtered = filterActivities(fetched, query);
        boolean hasFilter = query.hasCategories() || query.hasActivityKeywords();

        BigDecimal unfilteredTotal = sumCo2(fetched);
        BigDecimal effectiveTotal = hasFilter ? sumCo2(filtered) : unfilteredTotal;

        sb.append("RANGE_SUMMARY (").append(from).append(" to ").append(to).append("):\n");
        sb.append("  range_total_kg_co2e: ").append(safeScale(effectiveTotal, 2)).append("\n");
        if (hasFilter) {
            sb.append("  overall_unfiltered_range_total_kg_co2e: ").append(safeScale(unfilteredTotal, 2)).append("\n");
        }
        sb.append("  matching_record_count: ").append(filtered.size()).append("\n");

        Map<String, BigDecimal> catTotals = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> dailyTotals = new TreeMap<>();
        for (ActivityLog item : filtered) {
            String cat = item.getCategory() != null ? item.getCategory().toUpperCase(Locale.ROOT) : "OTHER";
            BigDecimal val = item.getCo2eKg() != null ? item.getCo2eKg() : BigDecimal.ZERO;
            catTotals.merge(cat, val, BigDecimal::add);
            if (item.getLogDate() != null) {
                dailyTotals.merge(item.getLogDate(), val, BigDecimal::add);
            }
        }
        appendCategoryMap(sb, "  category_breakdown_in_range", catTotals);
        appendDailyMap(sb, "  nonzero_daily_totals_in_range", dailyTotals);

        if (filtered.isEmpty()) {
            sb.append("  matching_logs_in_range: NONE (0 matching records found in this date range)\n");
        } else {
            int shown = Math.min(filtered.size(), MAX_RANGE_LOGS);
            sb.append("  matching_logs_in_range (showing ").append(shown).append(" of ").append(filtered.size()).append("):\n");
            for (ActivityLog item : filtered.stream().limit(MAX_RANGE_LOGS).toList()) {
                sb.append("    - ").append(formatActivityLogLine(item)).append("\n");
            }
        }
        return filtered.size();
    }

    private int appendMatchingActivitySummary(StringBuilder sb, Long orgId, ParsedQuery query) {
        List<ActivityLog> fetched = activityLogRepository.findAllByOrganizationIdAndLogDateBetween(
                orgId, ALL_TIME_FROM, ALL_TIME_TO);
        List<ActivityLog> matched = filterActivities(fetched, query);
        BigDecimal totalSum = sumCo2(matched);

        sb.append("MATCHING_ACTIVITY_SUMMARY:\n");
        if (query.hasCategories()) {
            sb.append("  filter_categories: ").append(query.categories()).append("\n");
        }
        if (query.hasActivityKeywords()) {
            sb.append("  filter_activity_keywords: ").append(query.activityKeywords()).append("\n");
        }
        sb.append("  matching_record_count: ").append(matched.size()).append("\n");
        sb.append("  total_matching_kg_co2e: ").append(safeScale(totalSum, 2)).append("\n");
        if (matched.isEmpty()) {
            sb.append("  matching_logs: NONE (0 matching records found)\n");
        } else {
            int shown = Math.min(matched.size(), MAX_MATCHING_ACTIVITY_LOGS);
            sb.append("  matching_logs (showing ").append(shown).append(" of ").append(matched.size()).append("):\n");
            for (ActivityLog item : matched.stream().limit(MAX_MATCHING_ACTIVITY_LOGS).toList()) {
                sb.append("    - ").append(formatActivityLogLine(item)).append("\n");
            }
        }
        return matched.size();
    }

    private void appendRecentDailyTotals(StringBuilder sb, Long orgId, LocalDate today) {
        LocalDate from = today.minusDays(13);
        List<DailyEmissionResponse> daily = activityLogRepository.aggregateDailyByOrganizationAndLogDateBetween(
                orgId, from, today, null);
        List<DailyEmissionResponse> nonZero = daily != null
                ? daily.stream()
                        .filter(d -> d.totalCo2Kg() != null && d.totalCo2Kg().compareTo(BigDecimal.ZERO) > 0)
                        .toList()
                : List.of();
        sb.append("RECENT_DAILY_TOTALS (last 14 days non-zero, ").append(from).append(" to ").append(today).append("):\n");
        if (nonZero.isEmpty()) {
            sb.append("  NONE (0.00 kg CO2e in last 14 days)\n");
        } else {
            for (DailyEmissionResponse d : nonZero) {
                sb.append("  - ").append(d.date()).append(": ").append(safeScale(d.totalCo2Kg(), 2)).append(" kg CO2e\n");
            }
        }
    }

    private void appendRecentOrgActivityLogs(StringBuilder sb, Long orgId) {
        List<ActivityLog> recent = activityLogRepository.findTopActivitiesByOrganizationIdAndLogDateBetween(
                orgId, ALL_TIME_FROM, ALL_TIME_TO, PageRequest.of(0, MAX_RECENT_LOGS));
        sb.append("RECENT_ORG_ACTIVITY_LOGS (up to ").append(MAX_RECENT_LOGS).append(" latest):\n");
        if (recent == null || recent.isEmpty()) {
            sb.append("  NONE (0 recorded activities)\n");
            return;
        }
        for (ActivityLog item : recent) {
            sb.append("  - ").append(formatActivityLogLine(item)).append("\n");
        }
    }

    private void appendMonthAndCategoryComparison(
            StringBuilder sb,
            YearMonth currentMonth,
            YearMonth previousMonth,
            BigDecimal prevMonthKg,
            BigDecimal curMonthKg,
            OrganizationAnalyticsResponse prevMonthAnalytics,
            OrganizationAnalyticsResponse curMonthAnalytics,
            Map<String, BigDecimal> allTimeCategoryTotals,
            OrganizationChatbotIntent intent,
            ParsedQuery query) {
        BigDecimal deltaKg = curMonthKg.subtract(prevMonthKg).setScale(2, RoundingMode.HALF_UP);
        String trendLabel;
        if (prevMonthKg.compareTo(BigDecimal.ZERO) == 0 && curMonthKg.compareTo(BigDecimal.ZERO) == 0) {
            trendLabel = "NO_ACTIVITY_DATA";
        } else if (prevMonthKg.compareTo(BigDecimal.ZERO) == 0) {
            trendLabel = "NO_PREVIOUS_MONTH_BASELINE";
        } else if (deltaKg.compareTo(BigDecimal.ZERO) < 0) {
            trendLabel = "REDUCED_IMPROVING";
        } else if (deltaKg.compareTo(BigDecimal.ZERO) > 0) {
            trendLabel = "INCREASED";
        } else {
            trendLabel = "UNCHANGED";
        }

        sb.append("MONTH_COMPARISON (").append(previousMonth).append(" vs ").append(currentMonth).append("):\n");
        sb.append("  previous_month_kg_co2e: ").append(prevMonthKg).append("\n");
        sb.append("  current_month_kg_co2e: ").append(curMonthKg).append("\n");
        sb.append("  difference_kg_co2e: ").append(deltaKg).append("\n");
        sb.append("  trend: ").append(trendLabel).append("\n");

        Map<String, BigDecimal> prevByCat = toCategoryMap(prevMonthAnalytics != null ? prevMonthAnalytics.categoryBreakdown() : List.of());
        Map<String, BigDecimal> curByCat = toCategoryMap(curMonthAnalytics != null ? curMonthAnalytics.categoryBreakdown() : List.of());
        Set<String> allCats = new TreeSet<>();
        allCats.addAll(prevByCat.keySet());
        allCats.addAll(curByCat.keySet());

        if (!allCats.isEmpty()) {
            sb.append("  category_changes (prev -> current):\n");
            String highestIncreaseCat = null;
            BigDecimal highestIncreaseVal = BigDecimal.ZERO;
            for (String cat : allCats) {
                BigDecimal p = prevByCat.getOrDefault(cat, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal c = curByCat.getOrDefault(cat, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal diff = c.subtract(p).setScale(2, RoundingMode.HALF_UP);
                sb.append("    - ").append(cat).append(": ").append(p).append(" -> ").append(c)
                        .append(" kg CO2e (diff ").append(diff).append(")\n");
                if (diff.compareTo(highestIncreaseVal) > 0) {
                    highestIncreaseVal = diff;
                    highestIncreaseCat = cat;
                }
            }
            if (highestIncreaseCat != null) {
                sb.append("  category_with_highest_increase: ").append(highestIncreaseCat)
                        .append(" (+").append(highestIncreaseVal).append(" kg CO2e)\n");
            }
        }

        if (intent == OrganizationChatbotIntent.ORG_COMPARISON && query != null && query.hasCategories()) {
            sb.append("REQUESTED_CATEGORY_COMPARISON:\n");
            List<Map.Entry<String, BigDecimal>> rankedAllTime = new ArrayList<>();
            for (String cat : query.categories()) {
                String upper = cat.toUpperCase(Locale.ROOT);
                BigDecimal allTime = safeScale(allTimeCategoryTotals.getOrDefault(upper, BigDecimal.ZERO), 2);
                BigDecimal prev = prevByCat.getOrDefault(upper, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal cur = curByCat.getOrDefault(upper, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal diff = cur.subtract(prev).setScale(2, RoundingMode.HALF_UP);
                sb.append("  - ").append(upper)
                        .append(": all_time=").append(allTime).append(" kg CO2e")
                        .append(" | previous_month=").append(prev).append(" kg CO2e")
                        .append(" | current_month=").append(cur).append(" kg CO2e")
                        .append(" | month_diff=").append(diff).append(" kg CO2e\n");
                rankedAllTime.add(Map.entry(upper, allTime));
            }
            if (rankedAllTime.size() >= 2) {
                rankedAllTime.sort((a, b) -> b.getValue().compareTo(a.getValue()));
                Map.Entry<String, BigDecimal> top = rankedAllTime.get(0);
                Map.Entry<String, BigDecimal> second = rankedAllTime.get(1);
                BigDecimal gap = top.getValue().subtract(second.getValue()).setScale(2, RoundingMode.HALF_UP);
                sb.append("  highest_requested_category_all_time: ").append(top.getKey())
                        .append(" (").append(top.getValue()).append(" kg CO2e)\n");
                sb.append("  difference_between_top_two_all_time_kg_co2e: ").append(gap).append("\n");
            }
        }
    }

    private int appendOrgEmployeeGoalsSection(StringBuilder sb, Long orgId) {
        List<Goal> goals = goalRepository.findAllByOrganizationId(orgId);
        if (goals == null || goals.isEmpty()) {
            sb.append("ORGANIZATION_EMPLOYEE_GOALS: NONE (0 employee sustainability goals exist in this organization yet)\n");
            return 0;
        }
        long activeCount = goals.stream().filter(g -> g.getStatus() == GoalStatus.ACTIVE).count();
        long completedCount = goals.stream().filter(g -> g.getStatus() == GoalStatus.COMPLETED).count();
        long otherCount = goals.size() - activeCount - completedCount;

        BigDecimal avgCurrentReduction = goals.stream()
                .map(g -> g.getCurrentReductionPercentage() != null ? g.getCurrentReductionPercentage() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(goals.size()), 2, RoundingMode.HALF_UP);

        BigDecimal avgTargetReduction = goals.stream()
                .map(g -> g.getTargetReductionPercentage() != null ? g.getTargetReductionPercentage() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(goals.size()), 2, RoundingMode.HALF_UP);

        sb.append("ORGANIZATION_EMPLOYEE_GOALS:\n");
        sb.append("  note: Goals in Carbon Tracker are set at the employee level; metrics below aggregate your organization's employees' goals.\n");
        sb.append("  total_employee_goals: ").append(goals.size()).append("\n");
        sb.append("  active_goals: ").append(activeCount).append("\n");
        sb.append("  completed_goals: ").append(completedCount).append("\n");
        sb.append("  other_status_goals: ").append(otherCount).append("\n");
        sb.append("  average_current_reduction_pct: ").append(avgCurrentReduction).append("%\n");
        sb.append("  average_target_reduction_pct: ").append(avgTargetReduction).append("%\n");
        sb.append("  goal_items (up to ").append(MAX_GOAL_ROWS).append("):\n");

        for (Goal g : goals.stream().limit(MAX_GOAL_ROWS).toList()) {
            String empName = g.getUser() != null ? sanitizeText(g.getUser().getName()) : "Employee";
            String categoryLabel = g.getCategory() != null && !g.getCategory().isBlank()
                    ? sanitizeText(g.getCategory()) : "OVERALL";
            sb.append("    - employee: ").append(empName)
                    .append(" | title: \"").append(sanitizeText(g.getTitle())).append("\"")
                    .append(" | status: ").append(g.getStatus() != null ? g.getStatus().name() : "UNKNOWN")
                    .append(" | category: ").append(categoryLabel)
                    .append(" | target_reduction_pct: ").append(safeScale(g.getTargetReductionPercentage(), 2)).append("%")
                    .append(" | current_reduction_pct: ").append(safeScale(g.getCurrentReductionPercentage(), 2)).append("%")
                    .append(" | baseline_kg: ").append(safeScale(g.getBaselineEmissions(), 2))
                    .append(" | target_kg: ").append(safeScale(g.getTargetEmissions(), 2))
                    .append(" | current_kg: ").append(safeScale(g.getCurrentEmissions(), 2))
                    .append(" | period: ").append(g.getStartDate()).append(" to ").append(g.getEndDate())
                    .append("\n");
        }
        return goals.size();
    }

    private void appendQueryFilters(StringBuilder sb, ParsedQuery query) {
        if (query == null) {
            return;
        }
        if (!query.hasDateOrRange() && !query.hasCategories() && !query.hasActivityKeywords()) {
            return;
        }
        sb.append("QUERY_FILTERS:\n");
        if (query.hasSpecificDates()) {
            sb.append("  requested_dates: ").append(query.requestedDates()).append("\n");
        }
        if (query.hasDateRange()) {
            sb.append("  requested_range: ").append(query.rangeFrom()).append(" to ").append(query.rangeTo()).append("\n");
        }
        if (query.dateDescription() != null && !query.dateDescription().isBlank()) {
            sb.append("  date_description: ").append(sanitizeText(query.dateDescription())).append("\n");
        }
        if (query.hasCategories()) {
            sb.append("  requested_categories: ").append(query.categories()).append("\n");
        }
        if (query.hasActivityKeywords()) {
            sb.append("  requested_activity_keywords: ").append(query.activityKeywords()).append("\n");
        }
    }

    private List<ActivityLog> filterActivities(List<ActivityLog> logs, ParsedQuery query) {
        if (logs == null || logs.isEmpty()) {
            return List.of();
        }
        if (query == null || (!query.hasCategories() && !query.hasActivityKeywords())) {
            return logs;
        }
        return logs.stream()
                .filter(logItem -> matchesCategory(logItem, query.categories()))
                .filter(logItem -> matchesActivityKeywords(logItem, query.activityKeywords()))
                .toList();
    }

    private boolean matchesCategory(ActivityLog item, Set<String> categories) {
        if (categories == null || categories.isEmpty()) {
            return true;
        }
        return item.getCategory() != null && categories.contains(item.getCategory().toUpperCase(Locale.ROOT));
    }

    private boolean matchesActivityKeywords(ActivityLog item, List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return true;
        }
        String code = item.getActivityType() != null ? item.getActivityType().trim().toLowerCase(Locale.ROOT) : "";
        String formatted = ChatbotContextService.formatActivityType(code).toLowerCase(Locale.ROOT);

        List<String> effectiveTokens = keywords.stream()
                .filter(Objects::nonNull)
                .map(k -> k.trim().toLowerCase(Locale.ROOT))
                .filter(k -> !k.isEmpty())
                .toList();
        if (effectiveTokens.size() > 1) {
            List<String> specific = effectiveTokens.stream().filter(k -> !"meal".equals(k)).toList();
            if (!specific.isEmpty()) {
                effectiveTokens = specific;
            }
        }
        for (String token : effectiveTokens) {
            if (code.contains(token) || formatted.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private void appendCategoryMap(StringBuilder sb, String header, Map<String, BigDecimal> categoryTotals) {
        if (categoryTotals == null || categoryTotals.isEmpty()) {
            sb.append(header).append(": NONE\n");
            return;
        }
        sb.append(header).append(":\n");
        categoryTotals.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .forEach(entry -> sb.append("    - ").append(entry.getKey()).append(": ")
                        .append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n"));
    }

    private void appendDailyMap(StringBuilder sb, String header, Map<LocalDate, BigDecimal> dailyTotals) {
        if (dailyTotals == null || dailyTotals.isEmpty()) {
            sb.append(header).append(": NONE\n");
            return;
        }
        sb.append(header).append(":\n");
        dailyTotals.forEach((date, total) -> {
            if (total != null && total.compareTo(BigDecimal.ZERO) > 0) {
                sb.append("    - ").append(date).append(": ").append(safeScale(total, 2)).append(" kg CO2e\n");
            }
        });
    }

    private String formatActivityLogLine(ActivityLog item) {
        String dateStr = item.getLogDate() != null ? item.getLogDate().toString() : "UNKNOWN";
        String empName = item.getUser() != null ? sanitizeText(item.getUser().getName()) : "Employee";
        String category = item.getCategory() != null ? item.getCategory().toUpperCase(Locale.ROOT) : "OTHER";
        String activity = ChatbotContextService.formatActivityType(item.getActivityType());
        String qty = item.getQuantity() != null ? item.getQuantity().stripTrailingZeros().toPlainString() : "0";
        String unit = item.getUnit() != null ? item.getUnit().trim() : "";
        String qtyUnit = unit.isEmpty() ? qty : qty + " " + unit;
        BigDecimal co2 = safeScale(item.getCo2eKg(), 2);
        return dateStr + " | " + empName + " | " + category + " | " + activity + " | " + qtyUnit + " | " + co2 + " kg CO2e";
    }

    private boolean isInYearMonth(OffsetDateTime timestamp, YearMonth targetMonth) {
        if (timestamp == null || targetMonth == null) {
            return false;
        }
        LocalDate localDate = timestamp.atZoneSameInstant(clock.getZone()).toLocalDate();
        return YearMonth.from(localDate).equals(targetMonth);
    }

    private BigDecimal sumCo2(List<ActivityLog> logs) {
        BigDecimal sum = BigDecimal.ZERO;
        if (logs != null) {
            for (ActivityLog item : logs) {
                if (item.getCo2eKg() != null) {
                    sum = sum.add(item.getCo2eKg());
                }
            }
        }
        return sum;
    }

    private BigDecimal sumDailyResponses(List<DailyEmissionResponse> rows) {
        BigDecimal sum = BigDecimal.ZERO;
        if (rows != null) {
            for (DailyEmissionResponse row : rows) {
                if (row.totalCo2Kg() != null) {
                    sum = sum.add(row.totalCo2Kg());
                }
            }
        }
        return safeScale(sum, 2);
    }

    private Map<String, BigDecimal> toCategoryMap(List<CategoryEmissionResponse> rows) {
        Map<String, BigDecimal> map = new HashMap<>();
        if (rows != null) {
            for (CategoryEmissionResponse row : rows) {
                if (row.category() != null) {
                    map.merge(row.category().toUpperCase(Locale.ROOT), safeScale(row.totalCo2Kg(), 2), BigDecimal::add);
                }
            }
        }
        return map;
    }

    private BigDecimal safeScale(BigDecimal val, int scale) {
        return (val != null ? val : BigDecimal.ZERO).setScale(scale, RoundingMode.HALF_UP);
    }

    private String sanitizeText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[\\r\\n]+", " ").trim();
    }
}
