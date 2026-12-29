package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.AdminOrganizationSummaryResponse;
import com.carbon.carbondet.dto.AdminOrganizationVerificationSummaryResponse;
import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.SupportStatisticsResponse;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.enums.AdminChatbotIntent;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.SupportTicketRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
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
 * Builds privacy-safe, allowlisted, PostgreSQL-backed platform context for the Admin AI Assistant.
 * Uses only aggregate counts, sums, and organization names; never exposes password hashes, tokens,
 * API keys, or unnecessary user/organization emails or PII.
 */
@Service
@Transactional(readOnly = true)
public class AdminChatbotContextService {

    public record AdminContextResult(
            boolean success,
            String contextText,
            int matchingRecordCount,
            String errorCode
    ) {}

    private record OrgEmployeeCount(
            Long organizationId,
            String organizationName,
            long totalEmployees,
            long activeEmployees
    ) {}

    private static final Logger log = LoggerFactory.getLogger(AdminChatbotContextService.class);
    private static final BigDecimal THOUSAND = new BigDecimal("1000");

    private final UserRepository userRepository;
    private final AdminOrganizationService adminOrganizationService;
    private final AdminOrganizationVerificationService adminOrganizationVerificationService;
    private final OrganizationRepository organizationRepository;
    private final OrganizationEmployeeRepository employeeRepository;
    private final ActivityLogRepository activityLogRepository;
    private final SupportTicketService supportTicketService;
    private final SupportTicketRepository supportTicketRepository;
    private final Clock clock;

    @Autowired
    public AdminChatbotContextService(
            UserRepository userRepository,
            AdminOrganizationService adminOrganizationService,
            AdminOrganizationVerificationService adminOrganizationVerificationService,
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            ActivityLogRepository activityLogRepository,
            SupportTicketService supportTicketService,
            SupportTicketRepository supportTicketRepository) {
        this(userRepository, adminOrganizationService, adminOrganizationVerificationService,
                organizationRepository, employeeRepository, activityLogRepository,
                supportTicketService, supportTicketRepository, Clock.systemDefaultZone());
    }

    public AdminChatbotContextService(
            UserRepository userRepository,
            AdminOrganizationService adminOrganizationService,
            AdminOrganizationVerificationService adminOrganizationVerificationService,
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            ActivityLogRepository activityLogRepository,
            SupportTicketService supportTicketService,
            SupportTicketRepository supportTicketRepository,
            Clock clock) {
        this.userRepository = userRepository;
        this.adminOrganizationService = adminOrganizationService;
        this.adminOrganizationVerificationService = adminOrganizationVerificationService;
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.activityLogRepository = activityLogRepository;
        this.supportTicketService = supportTicketService;
        this.supportTicketRepository = supportTicketRepository;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public AdminContextResult buildPlatformContext(AdminChatbotIntent intent, ParsedQuery query) {
        if (intent == null || !intent.requiresPlatformContext()) {
            return new AdminContextResult(true, null, 0, null);
        }
        try {
            LocalDate today = LocalDate.now(clock);
            LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate monthStart = today.withDayOfMonth(1);
            OffsetDateTime weekStartOffset = weekStart.atStartOfDay(clock.getZone()).toOffsetDateTime();
            OffsetDateTime monthStartOffset = monthStart.atStartOfDay(clock.getZone()).toOffsetDateTime();

            StringBuilder sb = new StringBuilder();
            sb.append("<verified_admin_data>\n");
            sb.append("CURRENT_DATE: ").append(today).append("\n");
            appendQueryFilters(sb, query);

            int matchingRecordCount = 0;

            if (intent == AdminChatbotIntent.PLATFORM_USER_STATS || intent == AdminChatbotIntent.PLATFORM_SUMMARY) {
                matchingRecordCount += appendUserStatistics(sb, weekStartOffset, monthStartOffset);
            }
            if (intent == AdminChatbotIntent.PLATFORM_ORG_STATS || intent == AdminChatbotIntent.PLATFORM_SUMMARY) {
                matchingRecordCount += appendOrganizationStatistics(sb);
            }
            if (intent == AdminChatbotIntent.PLATFORM_EMISSION_ANALYTICS || intent == AdminChatbotIntent.PLATFORM_SUMMARY) {
                matchingRecordCount += appendEmissionAnalytics(sb, today, weekStart, query);
            }
            if (intent == AdminChatbotIntent.PLATFORM_SUPPORT_STATS || intent == AdminChatbotIntent.PLATFORM_SUMMARY) {
                matchingRecordCount += appendSupportStatistics(sb, weekStartOffset);
            }

            sb.append("</verified_admin_data>");
            return new AdminContextResult(true, sb.toString(), matchingRecordCount, null);
        } catch (Exception ex) {
            log.error("Failed to retrieve admin platform context for intent={} errorType={}",
                    intent, ex.getClass().getSimpleName());
            return new AdminContextResult(false, null, 0, "DATA_RETRIEVAL_FAILED");
        }
    }

    public List<String> buildContextualSuggestions() {
        List<String> suggestions = new ArrayList<>(List.of(
                "Give me an overall platform summary.",
                "How many active and inactive users are on the platform?",
                "Show organization counts and the top organization by employees.",
                "What are total platform emissions this month vs last month?",
                "How many support tickets are pending or resolved?",
                "What is carbon footprint?"
        ));
        try {
            AdminOrganizationVerificationSummaryResponse verSummary = adminOrganizationVerificationService.getSummary();
            if (verSummary != null && verSummary.pendingApplications() > 0) {
                suggestions.set(2, "Review organization counts (" + verSummary.pendingApplications() + " pending verification).");
            }
            SupportStatisticsResponse supportStats = supportTicketService.getAdminStatistics();
            if (supportStats != null) {
                long pendingTickets = supportStats.openTickets() + supportStats.inProgressTickets();
                if (pendingTickets > 0) {
                    suggestions.set(4, "Show support ticket breakdown (" + pendingTickets + " pending).");
                }
            }
        } catch (Exception ignored) {
            // Fall back cleanly to static starter prompts
        }
        return suggestions;
    }

    private void appendQueryFilters(StringBuilder sb, ParsedQuery query) {
        if (query == null) {
            return;
        }
        if (!query.hasDateOrRange() && !query.hasCategories()) {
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
    }

    private int appendUserStatistics(
            StringBuilder sb,
            OffsetDateTime weekStartOffset,
            OffsetDateTime monthStartOffset) {
        long totalAccounts = userRepository.count();
        long activeAccounts = userRepository.countByActiveTrue();
        long inactiveAccounts = userRepository.countByActiveFalse();

        long totalAdmins = userRepository.countByRole(Role.ADMIN);
        long activeAdmins = userRepository.countByRoleAndActiveTrue(Role.ADMIN);
        long inactiveAdmins = userRepository.countByRoleAndActiveFalse(Role.ADMIN);

        long totalRoleUsers = userRepository.countByRole(Role.USER);
        long activeRoleUsers = userRepository.countByRoleAndActiveTrue(Role.USER);
        long inactiveRoleUsers = userRepository.countByRoleAndActiveFalse(Role.USER);

        long standaloneTotal = userRepository.countStandaloneUsers();
        long standaloneActive = userRepository.countStandaloneUsersByActive(true);
        long standaloneInactive = userRepository.countStandaloneUsersByActive(false);

        long[] employeeTotals = sumGroupedEmployeeCounts(employeeRepository.countEmployeesGroupedByOrganization());
        long employeeTotal = employeeTotals[0];
        long employeeActive = employeeTotals[1];
        long employeeInactive = Math.max(0L, employeeTotal - employeeActive);

        long registeredThisWeekAll = userRepository.countByCreatedAtGreaterThanEqual(weekStartOffset);
        long registeredThisWeekStandalone = userRepository.countStandaloneUsersCreatedSince(weekStartOffset);
        long registeredThisMonthAll = userRepository.countByCreatedAtGreaterThanEqual(monthStartOffset);
        long registeredThisMonthStandalone = userRepository.countStandaloneUsersCreatedSince(monthStartOffset);

        sb.append("USER_STATISTICS:\n");
        sb.append("  total_user_accounts_all_roles: ").append(totalAccounts).append("\n");
        sb.append("  active_user_accounts_all_roles: ").append(activeAccounts).append("\n");
        sb.append("  inactive_user_accounts_all_roles: ").append(inactiveAccounts).append("\n");
        sb.append("  admin_accounts_total: ").append(totalAdmins).append("\n");
        sb.append("  admin_accounts_active: ").append(activeAdmins).append("\n");
        sb.append("  admin_accounts_inactive: ").append(inactiveAdmins).append("\n");
        sb.append("  role_user_accounts_total: ").append(totalRoleUsers).append("\n");
        sb.append("  role_user_accounts_active: ").append(activeRoleUsers).append("\n");
        sb.append("  role_user_accounts_inactive: ").append(inactiveRoleUsers).append("\n");
        sb.append("  standalone_individual_users_total: ").append(standaloneTotal).append("\n");
        sb.append("  standalone_individual_users_active: ").append(standaloneActive).append("\n");
        sb.append("  standalone_individual_users_inactive: ").append(standaloneInactive).append("\n");
        sb.append("  organization_employee_accounts_total: ").append(employeeTotal).append("\n");
        sb.append("  organization_employee_accounts_active: ").append(employeeActive).append("\n");
        sb.append("  organization_employee_accounts_inactive: ").append(employeeInactive).append("\n");
        sb.append("  registered_this_week_all_accounts: ").append(registeredThisWeekAll).append("\n");
        sb.append("  registered_this_week_standalone_users: ").append(registeredThisWeekStandalone).append("\n");
        sb.append("  registered_this_month_all_accounts: ").append(registeredThisMonthAll).append("\n");
        sb.append("  registered_this_month_standalone_users: ").append(registeredThisMonthStandalone).append("\n");

        return safeToInt(totalAccounts);
    }

    private int appendOrganizationStatistics(StringBuilder sb) {
        AdminOrganizationSummaryResponse orgSummary = adminOrganizationService.getSummary();
        AdminOrganizationVerificationSummaryResponse verSummary = adminOrganizationVerificationService.getSummary();

        List<Organization> allOrgs = organizationRepository.findAll();
        Map<Long, String> orgNamesById = new HashMap<>();
        for (Organization org : allOrgs) {
            if (org.getId() != null) {
                orgNamesById.put(org.getId(), sanitizeText(org.getOrganizationName()));
            }
        }

        List<Object[]> grouped = employeeRepository.countEmployeesGroupedByOrganization();
        List<OrgEmployeeCount> orgEmployeeCounts = new ArrayList<>();
        long totalEmployeesAcrossOrgs = 0L;
        for (Object[] row : grouped) {
            Long orgId = row[0] != null ? ((Number) row[0]).longValue() : null;
            long total = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long active = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            totalEmployeesAcrossOrgs += total;
            if (orgId != null) {
                String orgName = orgNamesById.getOrDefault(orgId, "Organization #" + orgId);
                orgEmployeeCounts.add(new OrgEmployeeCount(orgId, orgName, total, active));
            }
        }
        orgEmployeeCounts.sort(Comparator
                .comparingLong(OrgEmployeeCount::totalEmployees).reversed()
                .thenComparing(Comparator.comparingLong(OrgEmployeeCount::activeEmployees).reversed())
                .thenComparing(OrgEmployeeCount::organizationName, String.CASE_INSENSITIVE_ORDER));

        sb.append("ORGANIZATION_STATISTICS:\n");
        sb.append("  total_organizations: ").append(orgSummary.totalOrganizations()).append("\n");
        sb.append("  active_organizations: ").append(orgSummary.activeOrganizations()).append("\n");
        sb.append("  inactive_organizations: ").append(orgSummary.inactiveOrganizations()).append("\n");
        sb.append("  verification_total_applications: ").append(verSummary.totalApplications()).append("\n");
        sb.append("  verification_approved_organizations: ").append(verSummary.approvedOrganizations()).append("\n");
        sb.append("  verification_pending_applications: ").append(verSummary.pendingApplications()).append("\n");
        sb.append("  verification_rejected_applications: ").append(verSummary.rejectedApplications()).append("\n");
        sb.append("  total_organization_employees: ").append(totalEmployeesAcrossOrgs).append("\n");
        sb.append("  total_organization_emissions_kg_co2e: ")
                .append(safeScale(orgSummary.totalOrganizationEmissionsKg(), 2)).append("\n");
        if (orgSummary.industries() == null || orgSummary.industries().isEmpty()) {
            sb.append("  industries: NONE\n");
        } else {
            List<String> sanitizedIndustries = orgSummary.industries().stream()
                    .map(this::sanitizeText)
                    .filter(s -> !s.isEmpty())
                    .toList();
            sb.append("  industries: ").append(sanitizedIndustries.isEmpty() ? "NONE" : sanitizedIndustries).append("\n");
        }

        if (orgEmployeeCounts.isEmpty()) {
            sb.append("  top_organization_by_employees: NONE (0 organization employees recorded)\n");
        } else {
            OrgEmployeeCount top = orgEmployeeCounts.get(0);
            sb.append("  top_organization_by_employees: ").append(top.organizationName())
                    .append(" (").append(top.totalEmployees()).append(" employees, ")
                    .append(top.activeEmployees()).append(" active)\n");
            sb.append("  top_organizations_by_employees:\n");
            for (OrgEmployeeCount entry : orgEmployeeCounts.stream().limit(5).toList()) {
                sb.append("    - ").append(entry.organizationName())
                        .append(": total_employees=").append(entry.totalEmployees())
                        .append(" | active_employees=").append(entry.activeEmployees()).append("\n");
            }
        }

        return safeToInt(orgSummary.totalOrganizations());
    }

    private int appendEmissionAnalytics(
            StringBuilder sb,
            LocalDate today,
            LocalDate weekStart,
            ParsedQuery query) {
        long totalActivities = activityLogRepository.count();
        BigDecimal totalKg = safeScale(activityLogRepository.sumCo2eAll(), 2);
        BigDecimal totalTonnes = totalKg.divide(THOUSAND, 4, RoundingMode.HALF_UP);
        long activitiesToday = activityLogRepository.countByLogDate(today);
        BigDecimal todayKg = safeScale(activityLogRepository.sumCo2eAllBetween(today, today), 2);
        BigDecimal weekKg = safeScale(activityLogRepository.sumCo2eAllBetween(weekStart, today), 2);

        YearMonth currentMonth = YearMonth.from(today);
        YearMonth previousMonth = currentMonth.minusMonths(1);
        LocalDate curStart = currentMonth.atDay(1);
        LocalDate prevStart = previousMonth.atDay(1);
        LocalDate prevEnd = previousMonth.atEndOfMonth();

        BigDecimal curMonthKg = safeScale(activityLogRepository.sumCo2eAllBetween(curStart, today), 2);
        BigDecimal prevMonthKg = safeScale(activityLogRepository.sumCo2eAllBetween(prevStart, prevEnd), 2);
        BigDecimal diffKg = curMonthKg.subtract(prevMonthKg).setScale(2, RoundingMode.HALF_UP);
        String trendLabel = resolveTrendLabel(prevMonthKg, curMonthKg, diffKg);

        List<CategoryEmissionResponse> allCategories = activityLogRepository.aggregateCategoriesAll();
        Map<String, BigDecimal> prevCatMap = toCategoryMap(
                activityLogRepository.aggregateCategoriesAllBetween(prevStart, prevEnd));
        Map<String, BigDecimal> curCatMap = toCategoryMap(
                activityLogRepository.aggregateCategoriesAllBetween(curStart, today));

        sb.append("EMISSION_ANALYTICS:\n");
        sb.append("  total_logged_activities_all_time: ").append(totalActivities).append("\n");
        sb.append("  total_platform_emissions_kg_co2e: ").append(totalKg).append("\n");
        sb.append("  total_platform_emissions_tonnes_co2e: ").append(totalTonnes).append("\n");
        sb.append("  activities_today: ").append(activitiesToday).append("\n");
        sb.append("  today_platform_emissions_kg_co2e: ").append(todayKg).append("\n");
        sb.append("  this_week_platform_emissions_kg_co2e: ").append(weekKg).append("\n");
        sb.append("  this_month_platform_emissions_kg_co2e: ").append(curMonthKg).append("\n");
        sb.append("  last_month_platform_emissions_kg_co2e: ").append(prevMonthKg).append("\n");
        sb.append("  month_over_month_difference_kg_co2e: ").append(diffKg).append("\n");
        sb.append("  month_over_month_trend: ").append(trendLabel).append("\n");

        if (allCategories == null || allCategories.isEmpty()) {
            sb.append("  CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E: NONE (0 recorded activities across platform)\n");
        } else {
            Map<String, BigDecimal> allCatMap = toCategoryMap(allCategories);
            List<Map.Entry<String, BigDecimal>> sortedCats = allCatMap.entrySet().stream()
                    .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                    .toList();
            sb.append("  CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E:\n");
            for (Map.Entry<String, BigDecimal> entry : sortedCats) {
                sb.append("    - ").append(entry.getKey()).append(": ")
                        .append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n");
            }
            sb.append("  highest_emission_category_all_time: ").append(sortedCats.get(0).getKey())
                    .append(" (").append(safeScale(sortedCats.get(0).getValue(), 2)).append(" kg CO2e)\n");
        }

        Set<String> monthCats = new TreeSet<>();
        monthCats.addAll(prevCatMap.keySet());
        monthCats.addAll(curCatMap.keySet());
        if (!monthCats.isEmpty()) {
            sb.append("  MONTH_COMPARISON_BY_CATEGORY (").append(previousMonth).append(" -> ").append(currentMonth).append("):\n");
            for (String cat : monthCats) {
                BigDecimal prevVal = prevCatMap.getOrDefault(cat, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal curVal = curCatMap.getOrDefault(cat, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                BigDecimal catDiff = curVal.subtract(prevVal).setScale(2, RoundingMode.HALF_UP);
                sb.append("    - ").append(cat).append(": ").append(prevVal).append(" -> ").append(curVal)
                        .append(" kg CO2e (diff ").append(catDiff).append(")\n");
            }
        }

        int matchingCount = safeToInt(totalActivities);
        if (query != null && query.hasSpecificDates()) {
            matchingCount = appendDateSpecificEmissionBreakdown(sb, query);
        } else if (query != null && query.hasDateRange()) {
            appendRangeEmissionSummary(sb, query);
        } else if (query != null && query.hasCategories()) {
            appendRequestedCategoryBreakdown(sb, query, toCategoryMap(allCategories), prevCatMap, curCatMap);
        }
        return matchingCount;
    }

    private int appendDateSpecificEmissionBreakdown(StringBuilder sb, ParsedQuery query) {
        List<LocalDate> dates = query.requestedDates().stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        if (dates.isEmpty()) {
            return 0;
        }
        long totalDateCount = 0L;
        sb.append("  DATE_SPECIFIC_EMISSION_BREAKDOWN:\n");
        for (LocalDate date : dates) {
            long count = activityLogRepository.countByLogDate(date);
            totalDateCount += count;
            BigDecimal total = safeScale(activityLogRepository.sumCo2eAllBetween(date, date), 2);
            Map<String, BigDecimal> catMap = toCategoryMap(activityLogRepository.aggregateCategoriesAllBetween(date, date));
            if (query.hasCategories()) {
                BigDecimal filteredTotal = sumSelectedCategories(catMap, query.categories());
                sb.append("    - ").append(date).append(": filtered_kg_co2e=").append(filteredTotal)
                        .append(" | unfiltered_total_kg_co2e=").append(total)
                        .append(" | total_activities_on_date=").append(count).append("\n");
            } else {
                sb.append("    - ").append(date).append(": total_kg_co2e=").append(total)
                        .append(" | matching_records=").append(count);
                if (count == 0L) {
                    sb.append(" | NONE (0 matching records found for this date)");
                }
                sb.append("\n");
            }
            if (!catMap.isEmpty()) {
                for (Map.Entry<String, BigDecimal> entry : catMap.entrySet().stream()
                        .sorted((a, b) -> b.getValue().compareTo(a.getValue())).toList()) {
                    if (!query.hasCategories() || query.categories().contains(entry.getKey())) {
                        sb.append("      * ").append(entry.getKey()).append(": ")
                                .append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n");
                    }
                }
            }
        }
        return safeToInt(totalDateCount);
    }

    private void appendRangeEmissionSummary(StringBuilder sb, ParsedQuery query) {
        LocalDate from = query.rangeFrom();
        LocalDate to = query.rangeTo();
        if (from.isAfter(to)) {
            LocalDate tmp = from;
            from = to;
            to = tmp;
        }
        BigDecimal total = safeScale(activityLogRepository.sumCo2eAllBetween(from, to), 2);
        Map<String, BigDecimal> catMap = toCategoryMap(activityLogRepository.aggregateCategoriesAllBetween(from, to));
        sb.append("  REQUESTED_RANGE_EMISSIONS (").append(from).append(" to ").append(to).append("):\n");
        if (query.hasCategories()) {
            BigDecimal filteredTotal = sumSelectedCategories(catMap, query.categories());
            sb.append("    filtered_range_total_kg_co2e: ").append(filteredTotal).append("\n");
            sb.append("    overall_unfiltered_range_total_kg_co2e: ").append(total).append("\n");
        } else {
            sb.append("    range_total_kg_co2e: ").append(total).append("\n");
        }
        if (catMap.isEmpty()) {
            sb.append("    category_breakdown_in_range: NONE\n");
        } else {
            sb.append("    category_breakdown_in_range:\n");
            catMap.entrySet().stream()
                    .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                    .forEach(entry -> {
                        if (!query.hasCategories() || query.categories().contains(entry.getKey())) {
                            sb.append("      - ").append(entry.getKey()).append(": ")
                                    .append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n");
                        }
                    });
        }
    }

    private void appendRequestedCategoryBreakdown(
            StringBuilder sb,
            ParsedQuery query,
            Map<String, BigDecimal> allCatMap,
            Map<String, BigDecimal> prevCatMap,
            Map<String, BigDecimal> curCatMap) {
        sb.append("  REQUESTED_CATEGORY_BREAKDOWN:\n");
        for (String cat : query.categories()) {
            String upper = cat.toUpperCase(Locale.ROOT);
            BigDecimal allTime = allCatMap.getOrDefault(upper, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            BigDecimal prev = prevCatMap.getOrDefault(upper, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            BigDecimal cur = curCatMap.getOrDefault(upper, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            sb.append("    - ").append(upper)
                    .append(": all_time=").append(allTime).append(" kg CO2e")
                    .append(" | last_month=").append(prev).append(" kg CO2e")
                    .append(" | this_month=").append(cur).append(" kg CO2e\n");
        }
    }

    private int appendSupportStatistics(StringBuilder sb, OffsetDateTime weekStartOffset) {
        SupportStatisticsResponse stats = supportTicketService.getAdminStatistics();
        long submittedThisWeek = supportTicketRepository.countByCreatedAtGreaterThanEqual(weekStartOffset);
        long pendingTickets = stats.openTickets() + stats.inProgressTickets();

        sb.append("SUPPORT_TICKET_STATISTICS:\n");
        sb.append("  total_tickets: ").append(stats.totalTickets()).append("\n");
        sb.append("  open_tickets: ").append(stats.openTickets()).append("\n");
        sb.append("  in_progress_tickets: ").append(stats.inProgressTickets()).append("\n");
        sb.append("  pending_tickets_open_plus_in_progress: ").append(pendingTickets).append("\n");
        sb.append("  resolved_tickets: ").append(stats.resolvedTickets()).append("\n");
        sb.append("  closed_tickets: ").append(stats.closedTickets()).append("\n");
        sb.append("  high_priority_tickets: ").append(stats.highPriorityTickets()).append("\n");
        sb.append("  submitted_this_week: ").append(submittedThisWeek).append("\n");

        return safeToInt(stats.totalTickets());
    }

    private long[] sumGroupedEmployeeCounts(List<Object[]> grouped) {
        long total = 0L;
        long active = 0L;
        if (grouped != null) {
            for (Object[] row : grouped) {
                total += row[1] != null ? ((Number) row[1]).longValue() : 0L;
                active += row[2] != null ? ((Number) row[2]).longValue() : 0L;
            }
        }
        return new long[]{total, active};
    }

    private Map<String, BigDecimal> toCategoryMap(List<CategoryEmissionResponse> rows) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        if (rows != null) {
            for (CategoryEmissionResponse row : rows) {
                if (row.category() != null) {
                    map.merge(row.category().toUpperCase(Locale.ROOT), safeScale(row.totalCo2Kg(), 2), BigDecimal::add);
                }
            }
        }
        return map;
    }

    private BigDecimal sumSelectedCategories(Map<String, BigDecimal> catMap, Set<String> selected) {
        BigDecimal sum = BigDecimal.ZERO;
        for (String cat : selected) {
            sum = sum.add(catMap.getOrDefault(cat.toUpperCase(Locale.ROOT), BigDecimal.ZERO));
        }
        return safeScale(sum, 2);
    }

    private String resolveTrendLabel(BigDecimal prevMonthKg, BigDecimal curMonthKg, BigDecimal diffKg) {
        if (prevMonthKg.compareTo(BigDecimal.ZERO) == 0 && curMonthKg.compareTo(BigDecimal.ZERO) == 0) {
            return "NO_ACTIVITY_DATA";
        }
        if (prevMonthKg.compareTo(BigDecimal.ZERO) == 0) {
            return "NO_PREVIOUS_MONTH_BASELINE";
        }
        int cmp = diffKg.compareTo(BigDecimal.ZERO);
        if (cmp < 0) {
            return "REDUCED_IMPROVING";
        }
        if (cmp > 0) {
            return "INCREASED";
        }
        return "UNCHANGED";
    }

    private BigDecimal safeScale(BigDecimal val, int scale) {
        return (val != null ? val : BigDecimal.ZERO).setScale(scale, RoundingMode.HALF_UP);
    }

    private int safeToInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, value));
    }

    private String sanitizeText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[\\r\\n]+", " ").trim();
    }
}
