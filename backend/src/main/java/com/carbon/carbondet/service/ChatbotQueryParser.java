package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ChatbotMessageRequest.ConversationTurn;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.Year;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Deterministic natural-language query parser for Carbon AI Assistant.
 * Extracts dates, date ranges, carbon categories, canonical activity_type codes,
 * and multi-turn follow-up context using the application's configured Clock.
 */
@Service
public class ChatbotQueryParser {

    public record ParsedQuery(
            List<LocalDate> requestedDates,
            LocalDate rangeFrom,
            LocalDate rangeTo,
            String dateDescription,
            Set<String> categories,
            List<String> activityKeywords,
            boolean inheritedDateFromHistory,
            boolean inheritedCategoryFromHistory
    ) {
        public ParsedQuery {
            requestedDates = requestedDates == null ? List.of() : List.copyOf(requestedDates);
            categories = categories == null
                    ? Set.of()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(categories));
            activityKeywords = activityKeywords == null ? List.of() : List.copyOf(activityKeywords);
        }

        public boolean hasSpecificDates() {
            return !requestedDates.isEmpty();
        }

        public boolean hasDateRange() {
            return rangeFrom != null && rangeTo != null;
        }

        public boolean hasDateOrRange() {
            return hasSpecificDates() || hasDateRange();
        }

        public boolean hasCategories() {
            return !categories.isEmpty();
        }

        public boolean hasActivityKeywords() {
            return !activityKeywords.isEmpty();
        }
    }

    private record HistoryTurnContext(
            String role,
            ParsedQuery parsed
    ) {}

    private record DateToken(
            int month,
            int day,
            Integer explicitYear
    ) {}

    private record AliasRule(
            Pattern pattern,
            String category,
            List<String> canonicalCodes,
            String readableToken
    ) {}

    private static final String MONTH_REGEX =
            "(january|jan|february|feb|march|mar|april|apr|may|june|jun|july|jul|august|aug|september|sept|sep|october|oct|november|nov|december|dec)";

    private static final String DAY_TOKEN_REGEX = "(?:0?[1-9]|[12]\\d|3[01])(?:st|nd|rd|th)?";

    private static final String NON_DATE_UNIT_LOOKAHEAD =
            "(?!\\s*(?:kg|km|kwh|m3|liters?|l\\b|g\\b|co2e?|meals?|days?|weeks?|months?|years?|minutes?|hours?|goals?|activities|items?|deliveries|percent|%))";

    private static final Pattern ISO_DATE_PATTERN =
            Pattern.compile("\\b((?:19|20)\\d{2})-(\\d{1,2})-(\\d{1,2})\\b");

    private static final Pattern NUMERIC_DATE_PATTERN =
            Pattern.compile("\\b(\\d{1,2})[/-](\\d{1,2})[/-]((?:19|20)\\d{2})\\b");

    private static final Pattern MONTH_FIRST_RANGE_PATTERN =
            Pattern.compile("\\b" + MONTH_REGEX + "\\s+(" + DAY_TOKEN_REGEX + ")\\s*(?:-|to|through)\\s*(" + DAY_TOKEN_REGEX + ")(?:\\s*,?\\s*((?:19|20)\\d{2}))?\\b");

    private static final Pattern MONTH_FIRST_MULTI_PATTERN =
            Pattern.compile("\\b" + MONTH_REGEX + "\\s+(" + DAY_TOKEN_REGEX
                    + "(?:\\s*(?:,\\s*(?:and\\s+)?|\\s*&\\s*|\\s+and\\s+)" + DAY_TOKEN_REGEX + NON_DATE_UNIT_LOOKAHEAD + ")*)"
                    + "(?:\\s*,?\\s*((?:19|20)\\d{2}))?\\b");

    private static final Pattern DAY_FIRST_MULTI_PATTERN =
            Pattern.compile("\\b(" + DAY_TOKEN_REGEX
                    + "(?:\\s*(?:,\\s*(?:and\\s+)?|\\s*&\\s*|\\s+and\\s+)" + DAY_TOKEN_REGEX + ")*)\\s+(?:of\\s+)?"
                    + MONTH_REGEX + "(?:\\s*,?\\s*((?:19|20)\\d{2}))?\\b");

    private static final Pattern DAY_EXTRACT_PATTERN =
            Pattern.compile("\\b(0?[1-9]|[12]\\d|3[01])(?:st|nd|rd|th)?\\b");

    private static final Pattern MONTH_YEAR_PATTERN =
            Pattern.compile("\\b" + MONTH_REGEX + "\\s*,?\\s*((?:19|20)\\d{2})\\b");

    private static final Pattern PREP_MONTH_PATTERN =
            Pattern.compile("\\b(?:in|for|during|of|about|on|since|from)\\s+" + MONTH_REGEX + "(?:\\s*,?\\s*((?:19|20)\\d{2}))?\\b");

    private static final Pattern LAST_N_DAYS_PATTERN =
            Pattern.compile("\\b(?:last|past)\\s+([a-z0-9-]+(?:\\s+[a-z-]+)?)\\s+days?\\b");

    private static final Pattern PREVIOUS_DAY_PATTERN =
            Pattern.compile("\\b(?:the\\s+)?(?:previous\\s+day|day\\s+before|prior\\s+day)\\b");

    private static final Pattern YESTERDAY_PATTERN =
            Pattern.compile("\\byesterday(?:'s|s)?\\b");

    private static final Pattern TODAY_PATTERN =
            Pattern.compile("\\btoday(?:'s|s)?\\b");

    private static final Pattern THIS_WEEK_PATTERN =
            Pattern.compile("\\b(?:this|current)\\s+week\\b");

    private static final Pattern LAST_WEEK_PATTERN =
            Pattern.compile("\\b(?:last|previous|past|prior)\\s+week\\b");

    private static final Pattern THIS_MONTH_PATTERN =
            Pattern.compile("\\b(?:this|current)\\s+month\\b");

    private static final Pattern LAST_MONTH_PATTERN =
            Pattern.compile("\\b(?:last|previous|past|prior)\\s+month\\b");

    private static final Pattern FOLLOW_UP_PHRASE_PATTERN =
            Pattern.compile("\\b(?:what about|how about|and about|previous day|day before|prior day|previous month|last month|reduce it|lower it|improve it|it|that|those|them|improve|reduce|same|instead|both days)\\b"
                    + "|\\bthis\\b(?!\\s+(?:month|week|year|carbon tracker|tracker|app|platform|tool|website|system))");

    private static final Pattern NON_FOLLOW_UP_GLOBAL_SCOPE_PATTERN =
            Pattern.compile("\\b(?:total|all time|overall|ever|carbon footprint|what is|how does|why does|advantage|how to use|goals?|on track|compare|comparison|which|show my|what were|what did|how much)\\b");

    private static final Pattern GENERAL_SUSTAINABILITY_TOPIC_PATTERN =
            Pattern.compile("\\b(?:climate change|global warming|deforestation|carbon neutral|net zero|greenhouse|fossil fuel|what is carbon footprint)\\b");

    private static final Pattern ASSISTANT_HIGHEST_CATEGORY_PATTERN =
            Pattern.compile("\\b(?:highest|top)\\s+(?:emission\\s+)?category\\s+(?:is|:)\\s*([a-z]+)\\b");

    private static final Map<String, Integer> MONTH_MAP = createMonthMap();
    private static final Map<String, Integer> WORD_NUMBER_MAP = createWordNumberMap();
    private static final List<AliasRule> ALIAS_RULES = createAliasRules();

    private final Clock clock;

    @Autowired
    public ChatbotQueryParser() {
        this(Clock.systemDefaultZone());
    }

    public ChatbotQueryParser(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public ParsedQuery parse(String message, List<ConversationTurn> history) {
        LocalDate today = LocalDate.now(clock);
        List<HistoryTurnContext> resolvedHistory = resolveHistory(history, today);
        return parseInternal(message, today, resolvedHistory, true);
    }

    private List<HistoryTurnContext> resolveHistory(List<ConversationTurn> history, LocalDate today) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        List<HistoryTurnContext> resolved = new ArrayList<>(history.size());
        for (ConversationTurn turn : history) {
            if (turn == null || turn.content() == null || turn.content().isBlank()) {
                continue;
            }
            String role = turn.role() != null ? turn.role().trim().toLowerCase(Locale.ROOT) : "user";
            if ("assistant".equals(role)) {
                ParsedQuery assistantParsed = parseAssistantTurn(turn.content(), today);
                resolved.add(new HistoryTurnContext("assistant", assistantParsed));
            } else {
                ParsedQuery userParsed = parseInternal(turn.content(), today, resolved, true);
                resolved.add(new HistoryTurnContext("user", userParsed));
            }
        }
        return resolved;
    }

    private ParsedQuery parseAssistantTurn(String content, LocalDate today) {
        String text = normalize(content);
        if (text.isEmpty()) {
            return emptyParsedQuery();
        }
        DateResolution dates = extractDates(text, today, List.of());
        Set<String> categories = new LinkedHashSet<>();
        Matcher highestMatcher = ASSISTANT_HIGHEST_CATEGORY_PATTERN.matcher(text);
        if (highestMatcher.find()) {
            String token = highestMatcher.group(1);
            categories.addAll(extractCategoriesAndActivities(token).categories());
        } else {
            Set<String> mentioned = extractCategoriesAndActivities(text).categories();
            // Only treat assistant turn as category-focused when it mentions a single category,
            // not when summarizing a multi-category breakdown.
            if (mentioned.size() == 1) {
                categories.addAll(mentioned);
            }
        }
        return new ParsedQuery(
                dates.requestedDates(),
                dates.rangeFrom(),
                dates.rangeTo(),
                dates.dateDescription(),
                categories,
                List.of(),
                false,
                false
        );
    }

    private ParsedQuery parseInternal(
            String message,
            LocalDate today,
            List<HistoryTurnContext> resolvedHistory,
            boolean allowFollowUpInheritance) {
        String text = normalize(message);
        if (text.isEmpty()) {
            return emptyParsedQuery();
        }

        DateResolution dates = extractDates(text, today, resolvedHistory);
        CategoryActivityMatch match = extractCategoriesAndActivities(text);

        List<LocalDate> requestedDates = dates.requestedDates();
        LocalDate rangeFrom = dates.rangeFrom();
        LocalDate rangeTo = dates.rangeTo();
        String dateDescription = dates.dateDescription();
        Set<String> categories = new LinkedHashSet<>(match.categories());
        List<String> activityKeywords = match.activityKeywords();

        boolean inheritedDate = false;
        boolean inheritedCategory = false;

        boolean hasDateOrRange = !requestedDates.isEmpty() || (rangeFrom != null && rangeTo != null);
        boolean hasCategory = !categories.isEmpty();

        if (allowFollowUpInheritance && !resolvedHistory.isEmpty() && isFollowUpCandidate(text, hasDateOrRange, hasCategory || !activityKeywords.isEmpty())) {
            if (!hasDateOrRange) {
                ParsedQuery priorDateSource = findLatestDateSource(resolvedHistory);
                if (priorDateSource != null) {
                    requestedDates = priorDateSource.requestedDates();
                    rangeFrom = priorDateSource.rangeFrom();
                    rangeTo = priorDateSource.rangeTo();
                    dateDescription = priorDateSource.dateDescription();
                    inheritedDate = true;
                }
            }
            if (!hasCategory) {
                Set<String> priorCategories = findLatestCategorySource(resolvedHistory);
                if (!priorCategories.isEmpty()) {
                    categories.addAll(priorCategories);
                    inheritedCategory = true;
                }
            }
        }

        return new ParsedQuery(
                requestedDates,
                rangeFrom,
                rangeTo,
                dateDescription,
                categories,
                activityKeywords,
                inheritedDate,
                inheritedCategory
        );
    }

    private boolean isFollowUpCandidate(String text, boolean hasDateOrRange, boolean hasCategoryOrActivity) {
        if (GENERAL_SUSTAINABILITY_TOPIC_PATTERN.matcher(text).find()) {
            return false;
        }
        if (FOLLOW_UP_PHRASE_PATTERN.matcher(text).find()) {
            return true;
        }
        if ((hasDateOrRange || hasCategoryOrActivity) && !NON_FOLLOW_UP_GLOBAL_SCOPE_PATTERN.matcher(text).find()) {
            int wordCount = text.split("\\s+").length;
            return wordCount <= 6;
        }
        return false;
    }

    private ParsedQuery findLatestDateSource(List<HistoryTurnContext> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            HistoryTurnContext ctx = history.get(i);
            if ("user".equals(ctx.role()) && ctx.parsed().hasDateOrRange()) {
                return ctx.parsed();
            }
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            HistoryTurnContext ctx = history.get(i);
            if (ctx.parsed().hasDateOrRange()) {
                return ctx.parsed();
            }
        }
        return null;
    }

    private Set<String> findLatestCategorySource(List<HistoryTurnContext> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            HistoryTurnContext ctx = history.get(i);
            if (ctx.parsed().hasCategories()) {
                return ctx.parsed().categories();
            }
        }
        return Set.of();
    }

    private LocalDate findSinglePriorDate(List<HistoryTurnContext> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            HistoryTurnContext ctx = history.get(i);
            if ("user".equals(ctx.role()) && ctx.parsed().hasSpecificDates()) {
                List<LocalDate> dates = ctx.parsed().requestedDates();
                return dates.size() == 1 ? dates.get(0) : null;
            }
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            HistoryTurnContext ctx = history.get(i);
            if (ctx.parsed().hasSpecificDates()) {
                List<LocalDate> dates = ctx.parsed().requestedDates();
                return dates.size() == 1 ? dates.get(0) : null;
            }
        }
        return null;
    }

    private record DateResolution(
            List<LocalDate> requestedDates,
            LocalDate rangeFrom,
            LocalDate rangeTo,
            String dateDescription
    ) {}

    private DateResolution extractDates(String text, LocalDate today, List<HistoryTurnContext> resolvedHistory) {
        StringBuilder working = new StringBuilder(text);
        TreeSet<LocalDate> specificDates = new TreeSet<>();
        LocalDate rangeFrom = null;
        LocalDate rangeTo = null;
        String rangeLabel = null;
        List<String> relativeDateLabels = new ArrayList<>();

        // 1. ISO dates (YYYY-MM-DD)
        Matcher isoMatcher = ISO_DATE_PATTERN.matcher(working.toString());
        while (isoMatcher.find()) {
            int year = parseIntSafe(isoMatcher.group(1));
            int month = parseIntSafe(isoMatcher.group(2));
            int day = parseIntSafe(isoMatcher.group(3));
            LocalDate parsed = safeDate(year, month, day);
            if (parsed != null) {
                specificDates.add(parsed);
            }
            blankRange(working, isoMatcher.start(), isoMatcher.end());
        }

        // 2. Numeric DD/MM/YYYY or MM/DD/YYYY
        Matcher numMatcher = NUMERIC_DATE_PATTERN.matcher(working.toString());
        while (numMatcher.find()) {
            int first = parseIntSafe(numMatcher.group(1));
            int second = parseIntSafe(numMatcher.group(2));
            int year = parseIntSafe(numMatcher.group(3));
            LocalDate parsed = parseNumericDate(first, second, year);
            if (parsed != null) {
                specificDates.add(parsed);
            }
            blankRange(working, numMatcher.start(), numMatcher.end());
        }

        // 3. Explicit month-first range ("December 7 - 9", "Dec 7 to 9")
        Matcher monthRangeMatcher = MONTH_FIRST_RANGE_PATTERN.matcher(working.toString());
        if (monthRangeMatcher.find()) {
            Integer month = MONTH_MAP.get(monthRangeMatcher.group(1));
            Integer day1 = parseDayToken(monthRangeMatcher.group(2));
            Integer day2 = parseDayToken(monthRangeMatcher.group(3));
            Integer explicitYear = parseYearNullable(monthRangeMatcher.group(4));
            if (month != null && day1 != null && day2 != null) {
                LocalDate d1 = resolveMonthDay(month, day1, explicitYear, today);
                LocalDate d2 = resolveMonthDay(month, day2, explicitYear, today);
                if (d1 != null && d2 != null) {
                    if (d1.isAfter(d2)) {
                        rangeFrom = d2;
                        rangeTo = d1;
                    } else {
                        rangeFrom = d1;
                        rangeTo = d2;
                    }
                    rangeLabel = rangeFrom + " to " + rangeTo;
                }
            }
            blankRange(working, monthRangeMatcher.start(), monthRangeMatcher.end());
        }

        // 4. Natural-language month-first and day-first multi-date tokens
        List<DateToken> naturalTokens = new ArrayList<>();

        Matcher monthFirstMatcher = MONTH_FIRST_MULTI_PATTERN.matcher(working.toString());
        while (monthFirstMatcher.find()) {
            Integer month = MONTH_MAP.get(monthFirstMatcher.group(1));
            String daysSegment = monthFirstMatcher.group(2);
            Integer explicitYear = parseYearNullable(monthFirstMatcher.group(3));
            if (month != null && daysSegment != null) {
                for (int day : extractDayNumbers(daysSegment)) {
                    naturalTokens.add(new DateToken(month, day, explicitYear));
                }
            }
            blankRange(working, monthFirstMatcher.start(), monthFirstMatcher.end());
        }

        Matcher dayFirstMatcher = DAY_FIRST_MULTI_PATTERN.matcher(working.toString());
        while (dayFirstMatcher.find()) {
            String daysSegment = dayFirstMatcher.group(1);
            Integer month = MONTH_MAP.get(dayFirstMatcher.group(2));
            Integer explicitYear = parseYearNullable(dayFirstMatcher.group(3));
            if (month != null && daysSegment != null) {
                for (int day : extractDayNumbers(daysSegment)) {
                    naturalTokens.add(new DateToken(month, day, explicitYear));
                }
            }
            blankRange(working, dayFirstMatcher.start(), dayFirstMatcher.end());
        }

        resolveNaturalTokens(naturalTokens, today, specificDates);

        // If user wrote "between <date1> and <date2>" or "from <date1> to <date2>" with 2 specific dates
        if (rangeFrom == null && specificDates.size() == 2
                && (text.contains("between ") || (text.contains("from ") && text.contains(" to ")))) {
            rangeFrom = specificDates.first();
            rangeTo = specificDates.last();
            rangeLabel = rangeFrom + " to " + rangeTo;
            specificDates.clear();
        }

        // 5. Relative date ranges
        String rem = working.toString();
        if (rangeFrom == null) {
            Matcher lastNDaysMatcher = LAST_N_DAYS_PATTERN.matcher(rem);
            if (lastNDaysMatcher.find()) {
                Integer n = parsePositiveNumberToken(lastNDaysMatcher.group(1));
                if (n != null && n >= 1 && n <= 3650) {
                    rangeFrom = today.minusDays(n - 1L);
                    rangeTo = today;
                    rangeLabel = "last " + n + " days (" + rangeFrom + " to " + rangeTo + ")";
                    blankRange(working, lastNDaysMatcher.start(), lastNDaysMatcher.end());
                    rem = working.toString();
                }
            }
        }
        if (rangeFrom == null && THIS_WEEK_PATTERN.matcher(rem).find()) {
            rangeFrom = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            rangeTo = today;
            rangeLabel = "this week (" + rangeFrom + " to " + rangeTo + ")";
        } else if (rangeFrom == null && LAST_WEEK_PATTERN.matcher(rem).find()) {
            LocalDate thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            rangeFrom = thisMonday.minusWeeks(1);
            rangeTo = thisMonday.minusDays(1);
            rangeLabel = "last week (" + rangeFrom + " to " + rangeTo + ")";
        } else if (rangeFrom == null && THIS_MONTH_PATTERN.matcher(rem).find()) {
            rangeFrom = today.withDayOfMonth(1);
            rangeTo = today;
            rangeLabel = "this month (" + rangeFrom + " to " + rangeTo + ")";
        } else if (rangeFrom == null && LAST_MONTH_PATTERN.matcher(rem).find()) {
            YearMonth prevMonth = YearMonth.from(today).minusMonths(1);
            rangeFrom = prevMonth.atDay(1);
            rangeTo = prevMonth.atEndOfMonth();
            rangeLabel = "last month (" + rangeFrom + " to " + rangeTo + ")";
        }

        // 6. Relative single dates
        if (TODAY_PATTERN.matcher(rem).find()) {
            specificDates.add(today);
            relativeDateLabels.add("today (" + today + ")");
        }
        if (YESTERDAY_PATTERN.matcher(rem).find()) {
            LocalDate yesterday = today.minusDays(1);
            specificDates.add(yesterday);
            relativeDateLabels.add("yesterday (" + yesterday + ")");
        }
        if (PREVIOUS_DAY_PATTERN.matcher(rem).find()) {
            LocalDate prior = findSinglePriorDate(resolvedHistory);
            LocalDate resolvedPrev = prior != null ? prior.minusDays(1) : today.minusDays(1);
            specificDates.add(resolvedPrev);
            relativeDateLabels.add("previous day (" + resolvedPrev + ")");
        }

        // 7. Month / Year references (only when no specific dates or range already found)
        if (specificDates.isEmpty() && rangeFrom == null) {
            Matcher monthYearMatcher = MONTH_YEAR_PATTERN.matcher(rem);
            if (monthYearMatcher.find()) {
                Integer month = MONTH_MAP.get(monthYearMatcher.group(1));
                Integer year = parseYearNullable(monthYearMatcher.group(2));
                if (month != null && year != null) {
                    YearMonth ym = YearMonth.of(year, month);
                    rangeFrom = ym.atDay(1);
                    LocalDate end = ym.atEndOfMonth();
                    rangeTo = (!rangeFrom.isAfter(today) && end.isAfter(today)) ? today : end;
                    rangeLabel = ym + " (" + rangeFrom + " to " + rangeTo + ")";
                }
            } else {
                Matcher prepMonthMatcher = PREP_MONTH_PATTERN.matcher(rem);
                if (prepMonthMatcher.find()) {
                    Integer month = MONTH_MAP.get(prepMonthMatcher.group(1));
                    Integer explicitYear = parseYearNullable(prepMonthMatcher.group(2));
                    if (month != null) {
                        int year = explicitYear != null
                                ? explicitYear
                                : (LocalDate.of(today.getYear(), month, 1).isAfter(today.plusDays(1))
                                        ? today.getYear() - 1
                                        : today.getYear());
                        YearMonth ym = YearMonth.of(year, month);
                        rangeFrom = ym.atDay(1);
                        LocalDate end = ym.atEndOfMonth();
                        rangeTo = (!rangeFrom.isAfter(today) && end.isAfter(today)) ? today : end;
                        rangeLabel = ym + " (" + rangeFrom + " to " + rangeTo + ")";
                    }
                }
            }
        }

        String description = buildDateDescription(specificDates, rangeFrom, rangeTo, rangeLabel, relativeDateLabels);
        return new DateResolution(List.copyOf(specificDates), rangeFrom, rangeTo, description);
    }

    private void resolveNaturalTokens(List<DateToken> tokens, LocalDate today, TreeSet<LocalDate> out) {
        if (tokens.isEmpty()) {
            return;
        }
        Set<Integer> explicitYears = new LinkedHashSet<>();
        for (DateToken token : tokens) {
            if (token.explicitYear() != null) {
                explicitYears.add(token.explicitYear());
            }
        }
        Integer sharedExplicitYear = explicitYears.size() == 1 ? explicitYears.iterator().next() : null;
        for (DateToken token : tokens) {
            Integer yearToUse = token.explicitYear() != null ? token.explicitYear() : sharedExplicitYear;
            LocalDate resolved = resolveMonthDay(token.month(), token.day(), yearToUse, today);
            if (resolved != null) {
                out.add(resolved);
            }
        }
    }

    private LocalDate resolveMonthDay(int month, int day, Integer explicitYear, LocalDate today) {
        if (explicitYear != null) {
            return safeDate(explicitYear, month, day);
        }
        int year = today.getYear();
        if (month == 2 && day == 29 && !Year.isLeap(year)) {
            MonthDay md = MonthDay.of(2, 29);
            if (md.isAfter(MonthDay.from(today.plusDays(1)))) {
                return safeDate(year - 1, 2, 29);
            }
            return null;
        }
        LocalDate candidate = safeDate(year, month, day);
        if (candidate == null) {
            return null;
        }
        if (candidate.isAfter(today.plusDays(1))) {
            return safeDate(year - 1, month, day);
        }
        return candidate;
    }

    private LocalDate parseNumericDate(int first, int second, int year) {
        if (first > 12 && second >= 1 && second <= 12) {
            return safeDate(year, second, first);
        }
        if (second > 12 && first >= 1 && first <= 12) {
            return safeDate(year, first, second);
        }
        if (first >= 1 && first <= 12 && second >= 1 && second <= 12) {
            // Default to DD/MM/YYYY when both fields are <= 12
            return safeDate(year, second, first);
        }
        return null;
    }

    private LocalDate safeDate(int year, int month, int day) {
        if (year < 1900 || year > 2100 || month < 1 || month > 12 || day < 1) {
            return null;
        }
        try {
            YearMonth ym = YearMonth.of(year, month);
            if (day > ym.lengthOfMonth()) {
                return null;
            }
            return LocalDate.of(year, month, day);
        } catch (DateTimeException e) {
            return null;
        }
    }

    private List<Integer> extractDayNumbers(String daysSegment) {
        List<Integer> days = new ArrayList<>();
        Matcher matcher = DAY_EXTRACT_PATTERN.matcher(daysSegment);
        while (matcher.find()) {
            int d = parseIntSafe(matcher.group(1));
            if (d >= 1 && d <= 31) {
                days.add(d);
            }
        }
        return days;
    }

    private Integer parseDayToken(String token) {
        if (token == null) {
            return null;
        }
        Matcher matcher = DAY_EXTRACT_PATTERN.matcher(token);
        if (matcher.find()) {
            int d = parseIntSafe(matcher.group(1));
            return (d >= 1 && d <= 31) ? d : null;
        }
        return null;
    }

    private Integer parseYearNullable(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        int y = parseIntSafe(token);
        return (y >= 1900 && y <= 2100) ? y : null;
    }

    private Integer parsePositiveNumberToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String cleaned = raw.trim().toLowerCase(Locale.ROOT);
        if (cleaned.matches("\\d+")) {
            return parseIntSafe(cleaned);
        }
        Integer direct = WORD_NUMBER_MAP.get(cleaned);
        if (direct != null) {
            return direct;
        }
        String normalizedHyphen = cleaned.replace('-', ' ').replaceAll("\\s+", " ");
        direct = WORD_NUMBER_MAP.get(normalizedHyphen);
        if (direct != null) {
            return direct;
        }
        String[] parts = normalizedHyphen.split(" ");
        if (parts.length == 2) {
            Integer tens = WORD_NUMBER_MAP.get(parts[0]);
            Integer ones = WORD_NUMBER_MAP.get(parts[1]);
            if (tens != null && ones != null && tens >= 20 && ones >= 1 && ones <= 9) {
                return tens + ones;
            }
        }
        return null;
    }

    private int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void blankRange(StringBuilder sb, int start, int end) {
        for (int i = start; i < end && i < sb.length(); i++) {
            sb.setCharAt(i, ' ');
        }
    }

    private String buildDateDescription(
            TreeSet<LocalDate> specificDates,
            LocalDate rangeFrom,
            LocalDate rangeTo,
            String rangeLabel,
            List<String> relativeDateLabels) {
        if (specificDates.isEmpty() && (rangeFrom == null || rangeTo == null)) {
            return null;
        }
        List<String> parts = new ArrayList<>();
        if (!specificDates.isEmpty()) {
            if (!relativeDateLabels.isEmpty() && relativeDateLabels.size() == specificDates.size()) {
                parts.addAll(relativeDateLabels);
            } else {
                parts.add(specificDates.stream().map(LocalDate::toString).collect(Collectors.joining(", ")));
            }
        }
        if (rangeFrom != null && rangeTo != null) {
            parts.add(rangeLabel != null ? rangeLabel : (rangeFrom + " to " + rangeTo));
        }
        return String.join("; ", parts);
    }

    private record CategoryActivityMatch(
            Set<String> categories,
            List<String> activityKeywords
    ) {}

    private CategoryActivityMatch extractCategoriesAndActivities(String text) {
        StringBuilder working = new StringBuilder(text);
        Set<String> categories = new LinkedHashSet<>();
        Set<String> activityKeywords = new LinkedHashSet<>();

        for (AliasRule rule : ALIAS_RULES) {
            Matcher matcher = rule.pattern().matcher(working.toString());
            boolean matched = false;
            while (matcher.find()) {
                matched = true;
                blankRange(working, matcher.start(), matcher.end());
            }
            if (matched) {
                categories.add(rule.category());
                activityKeywords.addAll(rule.canonicalCodes());
                if (rule.readableToken() != null) {
                    activityKeywords.add(rule.readableToken());
                }
            }
        }

        if (Pattern.compile("\\bmeals?\\b").matcher(text).find()) {
            categories.add("FOOD");
            activityKeywords.add("meal");
        }

        return new CategoryActivityMatch(categories, List.copyOf(activityKeywords));
    }

    private ParsedQuery emptyParsedQuery() {
        return new ParsedQuery(List.of(), null, null, null, Set.of(), List.of(), false, false);
    }

    private String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static Map<String, Integer> createMonthMap() {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("january", 1);
        map.put("jan", 1);
        map.put("february", 2);
        map.put("feb", 2);
        map.put("march", 3);
        map.put("mar", 3);
        map.put("april", 4);
        map.put("apr", 4);
        map.put("may", 5);
        map.put("june", 6);
        map.put("jun", 6);
        map.put("july", 7);
        map.put("jul", 7);
        map.put("august", 8);
        map.put("aug", 8);
        map.put("september", 9);
        map.put("sept", 9);
        map.put("sep", 9);
        map.put("october", 10);
        map.put("oct", 10);
        map.put("november", 11);
        map.put("nov", 11);
        map.put("december", 12);
        map.put("dec", 12);
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, Integer> createWordNumberMap() {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("one", 1);
        map.put("two", 2);
        map.put("couple", 2);
        map.put("couple of", 2);
        map.put("three", 3);
        map.put("four", 4);
        map.put("five", 5);
        map.put("six", 6);
        map.put("seven", 7);
        map.put("eight", 8);
        map.put("nine", 9);
        map.put("ten", 10);
        map.put("eleven", 11);
        map.put("twelve", 12);
        map.put("thirteen", 13);
        map.put("fourteen", 14);
        map.put("fifteen", 15);
        map.put("sixteen", 16);
        map.put("seventeen", 17);
        map.put("eighteen", 18);
        map.put("nineteen", 19);
        map.put("twenty", 20);
        map.put("thirty", 30);
        map.put("forty", 40);
        map.put("fifty", 50);
        map.put("sixty", 60);
        map.put("ninety", 90);
        return Collections.unmodifiableMap(map);
    }

    private static List<AliasRule> createAliasRules() {
        List<AliasRule> rules = new ArrayList<>();

        // Multi-word / specific disambiguating phrases first so they are consumed before single tokens
        rules.add(rule("\\bfood_compost\\b|\\bfood compost\\b", "WASTE", List.of("food_compost"), "compost"));
        rules.add(rule("\\belectric_car\\b|\\belectric cars?\\b|\\belectric vehicles?\\b|\\bevs?\\b", "TRANSPORTATION", List.of("electric_car"), "electric car"));
        rules.add(rule("\\bpetrol_car\\b|\\bpetrol cars?\\b", "TRANSPORTATION", List.of("petrol_car"), "petrol"));
        rules.add(rule("\\bdiesel_car\\b|\\bdiesel cars?\\b", "TRANSPORTATION", List.of("diesel_car"), "diesel"));
        rules.add(rule("\\bbus_ride\\b|\\bbus rides?\\b", "TRANSPORTATION", List.of("bus_ride"), "bus"));
        rules.add(rule("\\btrain_ride\\b|\\btrain rides?\\b", "TRANSPORTATION", List.of("train_ride"), "train"));
        rules.add(rule("\\bflight_short\\b|\\bshort flights?\\b|\\bdomestic flights?\\b|\\bshort[- ]haul flights?\\b", "TRANSPORTATION", List.of("flight_short"), "flight"));
        rules.add(rule("\\bflight_long\\b|\\blong flights?\\b|\\binternational flights?\\b|\\blong[- ]haul flights?\\b", "TRANSPORTATION", List.of("flight_long"), "flight"));
        rules.add(rule("\\bgrid_electricity\\b|\\bgrid electricity\\b", "ENERGY", List.of("grid_electricity"), "electricity"));
        rules.add(rule("\\bnatural_gas\\b|\\bnatural gas\\b", "ENERGY", List.of("natural_gas"), "gas"));
        rules.add(rule("\\bheating_oil\\b|\\bheating oil\\b", "ENERGY", List.of("heating_oil"), "heating"));
        rules.add(rule("\\bsolar_power\\b|\\bsolar power\\b|\\bsolar energy\\b", "ENERGY", List.of("solar_power"), "solar"));
        rules.add(rule("\\blandfill_waste\\b|\\blandfill waste\\b", "WASTE", List.of("landfill_waste"), "landfill"));
        rules.add(rule("\\brecycled_plastic\\b|\\brecycled plastics?\\b", "WASTE", List.of("recycled_plastic"), "plastic"));
        rules.add(rule("\\bclothing_item\\b|\\bclothing items?\\b", "SHOPPING", List.of("clothing_item"), "clothing"));
        rules.add(rule("\\bparcel_delivery\\b|\\bparcel deliver(?:y|ies)\\b", "SHOPPING", List.of("parcel_delivery"), "parcel"));
        rules.add(rule("\\bbeef_meal\\b|\\bbeef(?:\\s*/\\s*lamb)?\\s+meals?\\b", "FOOD", List.of("beef_meal"), "beef"));
        rules.add(rule("\\bpork_meal\\b|\\bpork\\s+meals?\\b", "FOOD", List.of("pork_meal"), "pork"));
        rules.add(rule("\\bfish_meal\\b|\\bfish(?:\\s*/\\s*seafood)?\\s+meals?\\b|\\bseafood\\s+meals?\\b", "FOOD", List.of("fish_meal"), "fish"));
        rules.add(rule("\\bvegetarian_meal\\b|\\bvegetarian\\s+meals?\\b", "FOOD", List.of("vegetarian_meal"), "vegetarian"));
        rules.add(rule("\\bvegan_meal\\b|\\bvegan\\s+meals?\\b", "FOOD", List.of("vegan_meal"), "vegan"));
        rules.add(rule("\\bdairy_milk\\b|\\bdairy\\s+milk\\b", "FOOD", List.of("dairy_milk"), "dairy"));

        // Specific single-word activity aliases
        rules.add(rule("\\bbeef\\b|\\blamb\\b", "FOOD", List.of("beef_meal"), "beef"));
        rules.add(rule("\\bpork\\b", "FOOD", List.of("pork_meal"), "pork"));
        rules.add(rule("\\bfish\\b|\\bseafood\\b", "FOOD", List.of("fish_meal"), "fish"));
        rules.add(rule("\\bvegetarian\\b|\\bveggie\\b", "FOOD", List.of("vegetarian_meal"), "vegetarian"));
        rules.add(rule("\\bvegan\\b", "FOOD", List.of("vegan_meal"), "vegan"));
        rules.add(rule("\\bdairy\\b|\\bmilk\\b", "FOOD", List.of("dairy_milk"), "dairy"));
        rules.add(rule("\\bmeals?\\b", "FOOD", List.of(), "meal"));
        rules.add(rule("\\bfoods?\\b|\\bdiet\\b|\\bsaapadu\\b|\\bsapadu\\b|\\bunavu\\b", "FOOD", List.of(), null));

        rules.add(rule("\\bpetrol\\b", "TRANSPORTATION", List.of("petrol_car"), "petrol"));
        rules.add(rule("\\bdiesel\\b", "TRANSPORTATION", List.of("diesel_car"), "diesel"));
        rules.add(rule("\\bcars?\\b", "TRANSPORTATION", List.of("petrol_car", "diesel_car", "electric_car"), "car"));
        rules.add(rule("\\bbus(?:es)?\\b", "TRANSPORTATION", List.of("bus_ride"), "bus"));
        rules.add(rule("\\btrains?\\b", "TRANSPORTATION", List.of("train_ride"), "train"));
        rules.add(rule("\\bsubway\\b|\\bmetro\\b", "TRANSPORTATION", List.of("subway"), "subway"));
        rules.add(rule("\\bflights?\\b|\\bflying\\b", "TRANSPORTATION", List.of("flight_short", "flight_long"), "flight"));
        rules.add(rule("\\bbicycles?\\b|\\bbikes?\\b|\\bcycling\\b", "TRANSPORTATION", List.of("bicycle"), "bicycle"));
        rules.add(rule("\\btransport(?:ation)?\\b|\\bcommut(?:e|ing)\\b|\\bdriving\\b", "TRANSPORTATION", List.of(), null));

        rules.add(rule("\\belectricity\\b|\\bgrid\\b", "ENERGY", List.of("grid_electricity"), "electricity"));
        rules.add(rule("\\bgas\\b", "ENERGY", List.of("natural_gas"), "gas"));
        rules.add(rule("\\bheating\\b", "ENERGY", List.of("heating_oil"), "heating"));
        rules.add(rule("\\bsolar\\b", "ENERGY", List.of("solar_power"), "solar"));
        rules.add(rule("\\benergy\\b|\\bminsaram\\b", "ENERGY", List.of(), null));

        rules.add(rule("\\blandfill\\b", "WASTE", List.of("landfill_waste"), "landfill"));
        rules.add(rule("\\bplastics?\\b|\\brecycl(?:e|ing)\\b", "WASTE", List.of("recycled_plastic"), "plastic"));
        rules.add(rule("\\bcompost(?:ing)?\\b", "WASTE", List.of("food_compost"), "compost"));
        rules.add(rule("\\bwaste\\b|\\btrash\\b|\\bgarbage\\b|\\bkuppai\\b", "WASTE", List.of(), null));

        rules.add(rule("\\bclothing\\b|\\bclothes\\b", "SHOPPING", List.of("clothing_item"), "clothing"));
        rules.add(rule("\\bsmartphones?\\b|\\bphones?\\b", "SHOPPING", List.of("smartphone"), "smartphone"));
        rules.add(rule("\\bparcels?\\b|\\bdeliver(?:y|ies)\\b|\\bpackages?\\b", "SHOPPING", List.of("parcel_delivery"), "parcel"));
        rules.add(rule("\\bshopping\\b|\\bpurchases?\\b", "SHOPPING", List.of(), null));

        return Collections.unmodifiableList(rules);
    }

    private static AliasRule rule(String regex, String category, List<String> canonicalCodes, String readableToken) {
        return new AliasRule(Pattern.compile(regex), category, canonicalCodes, readableToken);
    }
}
