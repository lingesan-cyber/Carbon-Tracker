package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.ChatbotIntent;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Builds privacy-safe, allowlisted, exact PostgreSQL-backed user context
 * using Carbon Tracker's existing calculation services (DashboardService, AnalyticsService, ActivityService, GoalService).
 * Never exposes PII (email, password hash, tokens, user IDs) to Gemini.
 */
@Service
public class ChatbotContextService {

    public record PersonalContextResult(
            boolean success,
            String contextText,
            int matchingRecordCount,
            String errorCode
    ) {}

    private static final Logger log = LoggerFactory.getLogger(ChatbotContextService.class);
    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final int MAX_RANGE_LOGS = 50;
    private static final int MAX_MATCHING_ACTIVITY_LOGS = 40;
    private static final int MAX_RECENT_LOGS = 15;
    private static final Map<String, String> ACTIVITY_LABELS = createActivityLabels();

    private final DashboardService dashboardService;
    private final AnalyticsService analyticsService;
    private final ActivityService activityService;
    private final GoalService goalService;
    private final ActivityLogRepository activityLogRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    @Autowired
    public ChatbotContextService(
            DashboardService dashboardService,
            AnalyticsService analyticsService,
            ActivityService activityService,
            GoalService goalService,
            ActivityLogRepository activityLogRepository,
            UserRepository userRepository) {
        this(dashboardService, analyticsService, activityService, goalService,
                activityLogRepository, userRepository, Clock.systemDefaultZone());
    }

    public ChatbotContextService(
            DashboardService dashboardService,
            AnalyticsService analyticsService,
            ActivityService activityService,
            GoalService goalService,
            ActivityLogRepository activityLogRepository,
            UserRepository userRepository,
            Clock clock) {
        this.dashboardService = dashboardService;
        this.analyticsService = analyticsService;
        this.activityService = activityService;
        this.goalService = goalService;
        this.activityLogRepository = activityLogRepository;
        this.userRepository = userRepository;
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public ChatbotContextService(
            DashboardService dashboardService,
            AnalyticsService analyticsService,
            GoalService goalService,
            ActivityLogRepository activityLogRepository,
            UserRepository userRepository) {
        this(dashboardService, analyticsService, null, goalService,
                activityLogRepository, userRepository, Clock.systemDefaultZone());
    }

    public PersonalContextResult buildPersonalContext(String email, ChatbotIntent intent) {
        return buildPersonalContext(email, intent, null);
    }

    public PersonalContextResult buildPersonalContext(String email, ChatbotIntent intent, ParsedQuery query) {
        if (email == null || email.isBlank()) {
            return new PersonalContextResult(false, null, 0, "DATA_RETRIEVAL_FAILED");
        }
        try {
            User user = userRepository.findByEmail(email).orElse(null);
            if (user == null) {
                return new PersonalContextResult(false, null, 0, "DATA_RETRIEVAL_FAILED");
            }

            DashboardResponse dashboard = dashboardService.get(email);
            LocalDate today = LocalDate.now(clock);
            YearMonth currentMonth = YearMonth.from(today);
            YearMonth previousMonth = currentMonth.minusMonths(1);

            LocalDate prevStart = previousMonth.atDay(1);
            LocalDate prevEnd = previousMonth.atEndOfMonth();
            LocalDate curStart = currentMonth.atDay(1);

            BigDecimal totalKg = safeScale(dashboard.totalCo2Kg(), 2);
            BigDecimal totalTonnes = totalKg.divide(THOUSAND, 4, RoundingMode.HALF_UP);
            BigDecimal todayKg = safeScale(dashboard.dailyCo2Kg(), 2);
            BigDecimal weekKg = safeScale(dashboard.weeklyCo2Kg(), 2);
            BigDecimal monthKg = safeScale(dashboard.monthlyCo2Kg(), 2);
            BigDecimal avgActivityKg = safeScale(dashboard.averageCo2Kg(), 2);

            StringBuilder sb = new StringBuilder();
            sb.append("<verified_user_data>\n");
            sb.append("USER_PREFERRED_LANGUAGE: ").append(
                    user.getPreferredLanguage() != null ? user.getPreferredLanguage() : "en").append("\n");
            sb.append("CURRENT_DATE: ").append(today).append("\n");
            appendQueryFilters(sb, query);

            sb.append("EMISSION_SUMMARY:\n");
            sb.append("  total_logged_activities: ").append(dashboard.totalActivities()).append("\n");
            sb.append("  total_emission_kg_co2e: ").append(totalKg).append("\n");
            sb.append("  total_emission_tonnes_co2e: ").append(totalTonnes).append("\n");
            sb.append("  today_emission_kg_co2e: ").append(todayKg).append("\n");
            sb.append("  this_week_emission_kg_co2e: ").append(weekKg).append("\n");
            sb.append("  this_month_emission_kg_co2e: ").append(monthKg).append("\n");
            sb.append("  average_per_activity_kg_co2e: ").append(avgActivityKg).append("\n");

            long activeDaysThisMonth = Math.max(1L, today.getDayOfMonth());
            BigDecimal avgDailyThisMonth = monthKg.divide(BigDecimal.valueOf(activeDaysThisMonth), 2, RoundingMode.HALF_UP);
            sb.append("  average_daily_emission_this_month_kg_co2e: ").append(avgDailyThisMonth).append("\n");

            if (dashboard.categoryWiseEmissions() != null && !dashboard.categoryWiseEmissions().isEmpty()) {
                List<Map.Entry<String, BigDecimal>> sortedCats = dashboard.categoryWiseEmissions().entrySet().stream()
                        .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                        .toList();
                sb.append("CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E:\n");
                for (Map.Entry<String, BigDecimal> entry : sortedCats) {
                    sb.append("  - ").append(entry.getKey()).append(": ").append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n");
                }
                sb.append("  highest_emission_category: ").append(sortedCats.get(0).getKey())
                        .append(" (").append(safeScale(sortedCats.get(0).getValue(), 2)).append(" kg CO2e)\n");
            } else {
                sb.append("CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E: NONE (user has 0 recorded activities)\n");
            }

            int matchingRecordCount = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, dashboard.totalActivities()));
            List<ActivityResponse> cachedUnfilteredAllLogs = null;

            if (query != null && query.hasSpecificDates()) {
                matchingRecordCount = appendDateSpecificBreakdown(sb, email, user.getId(), query);
            } else if (query != null && query.hasDateRange()) {
                matchingRecordCount = appendRangeSummary(sb, email, user.getId(), query);
            } else if (query != null && (query.hasCategories() || query.hasActivityKeywords())) {
                String singleCategory = singleCategoryOrNull(query);
                List<ActivityResponse> fetched = fetchActivities(email, user.getId(), null, null, singleCategory);
                if (singleCategory == null) {
                    cachedUnfilteredAllLogs = fetched;
                }
                matchingRecordCount = appendMatchingActivitySummary(sb, fetched, query);
            }

            if (intent == ChatbotIntent.PERSONAL_ACTIVITY || intent == ChatbotIntent.PERSONAL_EMISSION) {
                if (cachedUnfilteredAllLogs == null) {
                    cachedUnfilteredAllLogs = fetchActivities(email, user.getId(), null, null, null);
                }
                appendTopActivityTypes(sb, cachedUnfilteredAllLogs);
                appendRecentDailyTotals(sb, email, today);
                appendRecentActivityLogs(sb, cachedUnfilteredAllLogs);
            }

            if (intent == ChatbotIntent.PERSONAL_COMPARISON || intent == ChatbotIntent.PERSONAL_EMISSION) {
                appendMonthAndCategoryComparison(sb, email, user.getId(), today, currentMonth, previousMonth,
                        prevStart, prevEnd, curStart, dashboard, intent, query);
            }

            if (intent == ChatbotIntent.PERSONAL_GOAL || intent == ChatbotIntent.PERSONAL_EMISSION) {
                appendGoalsContext(sb, email);
            }

            sb.append("</verified_user_data>");
            return new PersonalContextResult(true, sb.toString(), matchingRecordCount, null);
        } catch (Exception ex) {
            log.error("Failed to retrieve personal chatbot context for intent={} errorType={}",
                    intent, ex.getClass().getSimpleName());
            return new PersonalContextResult(false, null, 0, "DATA_RETRIEVAL_FAILED");
        }
    }

    @Transactional(readOnly = true)
    public List<String> buildContextualSuggestions(String email) {
        List<String> suggestions = new ArrayList<>(List.of(
                "What is my total carbon emission?",
                "Which activity produces the most emissions?",
                "How can I reduce my carbon footprint?",
                "What is my monthly emission trend?",
                "Explain my current sustainability goals.",
                "What is carbon footprint?"
        ));
        if (email == null || email.isBlank()) {
            return suggestions;
        }
        try {
            DashboardResponse dashboard = dashboardService.get(email);
            if (dashboard.categoryWiseEmissions() != null && !dashboard.categoryWiseEmissions().isEmpty()) {
                String topCategory = dashboard.categoryWiseEmissions().entrySet().stream()
                        .max(Map.Entry.comparingByValue())
                        .map(Map.Entry::getKey)
                        .orElse(null);
                if (topCategory != null) {
                    String niceCat = topCategory.charAt(0) + topCategory.substring(1).toLowerCase(Locale.ROOT);
                    suggestions.set(2, "How can I reduce my " + niceCat + " emissions?");
                }
            }
        } catch (Exception ignored) {
            // Fall back to standard starter prompts
        }
        return suggestions;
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

    private int appendDateSpecificBreakdown(StringBuilder sb, String email, Long userId, ParsedQuery query) {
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
        String singleCategory = singleCategoryOrNull(query);
        List<ActivityResponse> fetched = fetchActivities(email, userId, minDate, maxDate, singleCategory);
        List<ActivityResponse> filtered = filterActivities(fetched, query);

        Map<LocalDate, List<ActivityResponse>> byDate = new HashMap<>();
        for (ActivityResponse item : filtered) {
            if (item.logDate() != null) {
                byDate.computeIfAbsent(item.logDate(), d -> new ArrayList<>()).add(item);
            }
        }

        int totalMatching = 0;
        sb.append("DATE_SPECIFIC_BREAKDOWN:\n");
        for (LocalDate date : requestedDates) {
            List<ActivityResponse> dateLogs = byDate.getOrDefault(date, List.of());
            totalMatching += dateLogs.size();
            if (dateLogs.isEmpty()) {
                sb.append("  - ").append(date).append(": total_kg_co2e=0.00 | matching_records=0")
                        .append(" | NONE (0 matching records found for this date)\n");
            } else {
                BigDecimal dateTotal = sumCo2(dateLogs);
                sb.append("  - ").append(date).append(": total_kg_co2e=").append(safeScale(dateTotal, 2))
                        .append(" | matching_records=").append(dateLogs.size()).append("\n");
                for (ActivityResponse item : dateLogs) {
                    sb.append("    * ").append(formatActivityLogLine(item)).append("\n");
                }
            }
        }
        return totalMatching;
    }

    private int appendRangeSummary(StringBuilder sb, String email, Long userId, ParsedQuery query) {
        LocalDate from = query.rangeFrom();
        LocalDate to = query.rangeTo();
        if (from.isAfter(to)) {
            LocalDate tmp = from;
            from = to;
            to = tmp;
        }

        AnalyticsResponse rangeAnalytics = analyticsService.get(email, from, to);
        String singleCategory = singleCategoryOrNull(query);
        List<ActivityResponse> fetched = fetchActivities(email, userId, from, to, singleCategory);
        List<ActivityResponse> filtered = filterActivities(fetched, query);
        boolean hasFilter = query.hasCategories() || query.hasActivityKeywords();

        BigDecimal analyticsTotal = BigDecimal.ZERO;
        if (rangeAnalytics != null && rangeAnalytics.daily() != null) {
            for (DailyEmissionResponse d : rangeAnalytics.daily()) {
                if (d.totalCo2Kg() != null) {
                    analyticsTotal = analyticsTotal.add(d.totalCo2Kg());
                }
            }
        }

        BigDecimal effectiveTotal = hasFilter ? sumCo2(filtered) : analyticsTotal;

        sb.append("RANGE_SUMMARY (").append(from).append(" to ").append(to).append("):\n");
        sb.append("  range_total_kg_co2e: ").append(safeScale(effectiveTotal, 2)).append("\n");
        if (hasFilter) {
            sb.append("  overall_unfiltered_range_total_kg_co2e: ").append(safeScale(analyticsTotal, 2)).append("\n");
        }
        sb.append("  matching_record_count: ").append(filtered.size()).append("\n");

        if (hasFilter) {
            Map<String, BigDecimal> filteredCatTotals = new LinkedHashMap<>();
            Map<LocalDate, BigDecimal> filteredDailyTotals = new TreeMap<>();
            for (ActivityResponse item : filtered) {
                String cat = item.category() != null ? item.category().toUpperCase(Locale.ROOT) : "OTHER";
                BigDecimal val = item.co2eKg() != null ? item.co2eKg() : BigDecimal.ZERO;
                filteredCatTotals.merge(cat, val, BigDecimal::add);
                if (item.logDate() != null) {
                    filteredDailyTotals.merge(item.logDate(), val, BigDecimal::add);
                }
            }
            appendCategoryMap(sb, "  category_breakdown_in_range", filteredCatTotals);
            appendDailyMap(sb, "  nonzero_daily_totals_in_range", filteredDailyTotals);
        } else {
            Map<String, BigDecimal> rangeCatTotals = new LinkedHashMap<>();
            if (rangeAnalytics != null && rangeAnalytics.categories() != null) {
                for (CategoryEmissionResponse c : rangeAnalytics.categories()) {
                    if (c.category() != null && c.totalCo2Kg() != null
                            && c.totalCo2Kg().compareTo(BigDecimal.ZERO) > 0) {
                        rangeCatTotals.merge(c.category().toUpperCase(Locale.ROOT), c.totalCo2Kg(), BigDecimal::add);
                    }
                }
            }
            Map<LocalDate, BigDecimal> rangeDailyTotals = new TreeMap<>();
            if (rangeAnalytics != null && rangeAnalytics.daily() != null) {
                for (DailyEmissionResponse d : rangeAnalytics.daily()) {
                    if (d.date() != null && d.totalCo2Kg() != null
                            && d.totalCo2Kg().compareTo(BigDecimal.ZERO) > 0) {
                        rangeDailyTotals.put(d.date(), d.totalCo2Kg());
                    }
                }
            }
            appendCategoryMap(sb, "  category_breakdown_in_range", rangeCatTotals);
            appendDailyMap(sb, "  nonzero_daily_totals_in_range", rangeDailyTotals);
        }

        if (filtered.isEmpty()) {
            sb.append("  matching_logs_in_range: NONE (0 matching records found in this date range)\n");
        } else {
            int shown = Math.min(filtered.size(), MAX_RANGE_LOGS);
            sb.append("  matching_logs_in_range (showing ").append(shown).append(" of ").append(filtered.size()).append("):\n");
            for (ActivityResponse item : filtered.stream().limit(MAX_RANGE_LOGS).toList()) {
                sb.append("    - ").append(formatActivityLogLine(item)).append("\n");
            }
        }
        return filtered.size();
    }

    private int appendMatchingActivitySummary(StringBuilder sb, List<ActivityResponse> fetched, ParsedQuery query) {
        List<ActivityResponse> matched = filterActivities(fetched, query);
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
            for (ActivityResponse item : matched.stream().limit(MAX_MATCHING_ACTIVITY_LOGS).toList()) {
                sb.append("    - ").append(formatActivityLogLine(item)).append("\n");
            }
        }
        return matched.size();
    }

    private void appendTopActivityTypes(StringBuilder sb, List<ActivityResponse> logs) {
        if (logs == null || logs.isEmpty()) {
            return;
        }
        Map<String, BigDecimal> byActivityType = new HashMap<>();
        Map<String, String> activityCat = new HashMap<>();
        for (ActivityResponse a : logs) {
            String type = a.activityType() != null && !a.activityType().isBlank() ? a.activityType() : "UNKNOWN";
            BigDecimal val = a.co2eKg() != null ? a.co2eKg() : BigDecimal.ZERO;
            byActivityType.merge(type, val, BigDecimal::add);
            activityCat.putIfAbsent(type, a.category() != null ? a.category().toUpperCase(Locale.ROOT) : "OTHER");
        }
        List<Map.Entry<String, BigDecimal>> topTypes = byActivityType.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .limit(5)
                .toList();
        sb.append("TOP_ACTIVITY_TYPES_ALL_TIME:\n");
        for (Map.Entry<String, BigDecimal> entry : topTypes) {
            sb.append("  - ").append(formatActivityType(entry.getKey()))
                    .append(" [").append(activityCat.get(entry.getKey())).append("]: ")
                    .append(safeScale(entry.getValue(), 2)).append(" kg CO2e\n");
        }
    }

    private void appendRecentDailyTotals(StringBuilder sb, String email, LocalDate today) {
        LocalDate from = today.minusDays(13);
        AnalyticsResponse recentAnalytics = analyticsService.get(email, from, today);
        List<DailyEmissionResponse> nonZero = recentAnalytics != null && recentAnalytics.daily() != null
                ? recentAnalytics.daily().stream()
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

    private void appendRecentActivityLogs(StringBuilder sb, List<ActivityResponse> logs) {
        sb.append("RECENT_ACTIVITY_LOGS (up to ").append(MAX_RECENT_LOGS).append(" latest):\n");
        if (logs == null || logs.isEmpty()) {
            sb.append("  NONE (0 recorded activities)\n");
            return;
        }
        for (ActivityResponse item : logs.stream().limit(MAX_RECENT_LOGS).toList()) {
            sb.append("  - ").append(formatActivityLogLine(item)).append("\n");
        }
    }

    private void appendMonthAndCategoryComparison(
            StringBuilder sb,
            String email,
            Long userId,
            LocalDate today,
            YearMonth currentMonth,
            YearMonth previousMonth,
            LocalDate prevStart,
            LocalDate prevEnd,
            LocalDate curStart,
            DashboardResponse dashboard,
            ChatbotIntent intent,
            ParsedQuery query) {
        AnalyticsResponse analytics = analyticsService.get(email, prevStart, today);
        BigDecimal prevMonthKg = BigDecimal.ZERO;
        BigDecimal curMonthKg = BigDecimal.ZERO;
        if (analytics != null && analytics.monthly() != null) {
            for (MonthlyEmissionResponse m : analytics.monthly()) {
                if (previousMonth.equals(m.month())) {
                    prevMonthKg = safeScale(m.totalCo2Kg(), 2);
                } else if (currentMonth.equals(m.month())) {
                    curMonthKg = safeScale(m.totalCo2Kg(), 2);
                }
            }
        }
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

        Map<String, BigDecimal> prevByCat = toCategoryMap(
                activityLogRepository.aggregateCategoriesByUserIdAndLogDateBetween(userId, prevStart, prevEnd));
        Map<String, BigDecimal> curByCat = toCategoryMap(
                activityLogRepository.aggregateCategoriesByUserIdAndLogDateBetween(userId, curStart, today));
        Set<String> allCats = new TreeSet<>();
        allCats.addAll(prevByCat.keySet());
        allCats.addAll(curByCat.keySet());
        if (!allCats.isEmpty()) {
            sb.append("  category_changes (prev -> current):\n");
            String highestIncreaseCat = null;
            BigDecimal highestIncreaseVal = BigDecimal.ZERO;
            for (String cat : allCats) {
                BigDecimal p = prevByCat.getOrDefault(cat, BigDecimal.ZERO);
                BigDecimal c = curByCat.getOrDefault(cat, BigDecimal.ZERO);
                BigDecimal diff = c.subtract(p);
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

        if (intent == ChatbotIntent.PERSONAL_COMPARISON && query != null && query.hasCategories()) {
            Map<String, BigDecimal> allTimeCats = new HashMap<>();
            if (dashboard.categoryWiseEmissions() != null) {
                dashboard.categoryWiseEmissions().forEach((k, v) -> {
                    if (k != null) {
                        allTimeCats.put(k.toUpperCase(Locale.ROOT), safeScale(v, 2));
                    }
                });
            }
            sb.append("REQUESTED_CATEGORY_COMPARISON:\n");
            List<Map.Entry<String, BigDecimal>> rankedAllTime = new ArrayList<>();
            for (String cat : query.categories()) {
                String upper = cat.toUpperCase(Locale.ROOT);
                BigDecimal allTime = allTimeCats.getOrDefault(upper, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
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

    private void appendGoalsContext(StringBuilder sb, String email) {
        List<GoalResponse> goals = goalService.findAll(email);
        if (goals.isEmpty()) {
            sb.append("GOALS: NONE (user has not created any sustainability goals yet)\n");
        } else {
            sb.append("GOALS (total ").append(goals.size()).append("):\n");
            for (GoalResponse g : goals.stream().limit(8).toList()) {
                sb.append("  - title: \"").append(sanitizeText(g.title())).append("\"")
                        .append(" | status: ").append(g.status())
                        .append(" | category: ").append(sanitizeText(g.categoryLabel()))
                        .append(" | target_reduction_pct: ").append(safeScale(g.targetReductionPercentage(), 2)).append("%")
                        .append(" | current_reduction_pct: ").append(safeScale(g.currentReductionPercentage(), 2)).append("%")
                        .append(" | completion_pct: ").append(safeScale(g.completionPercentage(), 2)).append("%")
                        .append(" | baseline_kg: ").append(safeScale(g.baselineEmissions(), 2))
                        .append(" | target_kg: ").append(safeScale(g.targetEmissions(), 2))
                        .append(" | current_kg: ").append(safeScale(g.currentEmissions(), 2))
                        .append(" | prediction: ").append(g.predictionStatus() != null ? g.predictionStatus() : "N/A")
                        .append(" | days_remaining: ").append(g.daysRemaining() != null ? g.daysRemaining() : 0)
                        .append(" | period: ").append(g.startDate()).append(" to ").append(g.endDate())
                        .append("\n");
            }
        }
    }

    private List<ActivityResponse> fetchActivities(
            String email, Long userId, LocalDate from, LocalDate to, String singleCategory) {
        if (activityService != null) {
            List<ActivityResponse> rows = activityService.findAll(email, from, to, singleCategory);
            return rows != null ? rows : List.of();
        }
        List<ActivityLog> logs;
        if (from != null && to != null && singleCategory != null) {
            logs = activityLogRepository
                    .findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                            userId, singleCategory, from, to);
        } else if (from != null && to != null) {
            logs = activityLogRepository
                    .findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(userId, from, to);
        } else if (singleCategory != null) {
            logs = activityLogRepository
                    .findAllByUserIdAndCategoryIgnoreCaseOrderByLogDateDescCreatedAtDesc(userId, singleCategory);
        } else {
            logs = activityLogRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(userId);
        }
        return logs.stream().map(ActivityResponse::from).toList();
    }

    private List<ActivityResponse> filterActivities(List<ActivityResponse> logs, ParsedQuery query) {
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

    private boolean matchesCategory(ActivityResponse item, Set<String> categories) {
        if (categories == null || categories.isEmpty()) {
            return true;
        }
        return item.category() != null && categories.contains(item.category().toUpperCase(Locale.ROOT));
    }

    private boolean matchesActivityKeywords(ActivityResponse item, List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return true;
        }
        String code = item.activityType() != null ? item.activityType().trim().toLowerCase(Locale.ROOT) : "";
        String label = ACTIVITY_LABELS.getOrDefault(code, "").toLowerCase(Locale.ROOT);

        List<String> canonicalMatches = keywords.stream()
                .filter(Objects::nonNull)
                .map(k -> k.trim().toLowerCase(Locale.ROOT))
                .filter(ACTIVITY_LABELS::containsKey)
                .toList();
        if (!canonicalMatches.isEmpty()) {
            return canonicalMatches.contains(code);
        }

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
            if (code.contains(token) || label.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private String singleCategoryOrNull(ParsedQuery query) {
        if (query != null && query.categories().size() == 1) {
            return query.categories().iterator().next();
        }
        return null;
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

    private String formatActivityLogLine(ActivityResponse item) {
        String dateStr = item.logDate() != null ? item.logDate().toString() : "UNKNOWN";
        String category = item.category() != null ? item.category().toUpperCase(Locale.ROOT) : "OTHER";
        String activity = formatActivityType(item.activityType());
        String qty = item.quantity() != null ? item.quantity().stripTrailingZeros().toPlainString() : "0";
        String unit = item.unit() != null ? item.unit().trim() : "";
        String qtyUnit = unit.isEmpty() ? qty : qty + " " + unit;
        BigDecimal co2 = safeScale(item.co2eKg(), 2);
        return dateStr + " | " + category + " | " + activity + " | " + qtyUnit + " | " + co2 + " kg CO2e";
    }

    static String formatActivityType(String activityType) {
        if (activityType == null || activityType.isBlank()) {
            return "UNKNOWN";
        }
        String trimmed = activityType.trim();
        String label = ACTIVITY_LABELS.get(trimmed.toLowerCase(Locale.ROOT));
        return label != null ? trimmed + " (" + label + ")" : trimmed;
    }

    private BigDecimal sumCo2(List<ActivityResponse> logs) {
        BigDecimal sum = BigDecimal.ZERO;
        if (logs != null) {
            for (ActivityResponse item : logs) {
                if (item.co2eKg() != null) {
                    sum = sum.add(item.co2eKg());
                }
            }
        }
        return sum;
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
        if (raw == null) return "";
        return raw.replaceAll("[\\r\\n]+", " ").trim();
    }

    private static Map<String, String> createActivityLabels() {
        Map<String, String> labels = new LinkedHashMap<>();
        // Transportation
        labels.put("petrol_car", "Petrol / Gasoline Car");
        labels.put("diesel_car", "Diesel Car");
        labels.put("electric_car", "Electric Vehicle (EV)");
        labels.put("bus_ride", "Public Bus");
        labels.put("train_ride", "Train / Rail Transit");
        labels.put("subway", "Subway / Metro");
        labels.put("flight_short", "Domestic / Short Flight (<1000km)");
        labels.put("flight_long", "Long-haul Flight (>1000km)");
        labels.put("bicycle", "Bicycle / Walking");
        // Energy
        labels.put("grid_electricity", "Grid Electricity");
        labels.put("natural_gas", "Natural Gas");
        labels.put("heating_oil", "Heating Oil");
        labels.put("solar_power", "Rooftop Solar Generated");
        // Food
        labels.put("beef_meal", "Beef / Lamb Meal");
        labels.put("pork_meal", "Pork / Poultry Meal");
        labels.put("fish_meal", "Fish / Seafood Meal");
        labels.put("vegetarian_meal", "Vegetarian Meal");
        labels.put("vegan_meal", "Plant-Based / Vegan Meal");
        labels.put("dairy_milk", "Cow Milk / Dairy");
        // Waste
        labels.put("landfill_waste", "Landfill / Mixed Garbage");
        labels.put("recycled_plastic", "Recycled Plastic / Metal");
        labels.put("food_compost", "Organic Waste Composted");
        // Shopping
        labels.put("clothing_item", "New Fast-Fashion Garment");
        labels.put("smartphone", "New Smartphone / Tablet");
        labels.put("parcel_delivery", "E-commerce Standard Delivery");
        return Collections.unmodifiableMap(labels);
    }
}
