package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.AnalyticsResponse;
import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.DailyEmissionResponse;
import com.carbon.carbondet.dto.MonthlyEmissionResponse;
import com.carbon.carbondet.dto.WeeklyEmissionResponse;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {
    private static final List<String> REQUIRED_CATEGORIES =
            List.of("TRANSPORTATION", "ENERGY", "FOOD", "SHOPPING");

    private final ActivityLogRepository activityRepository;
    private final UserRepository userRepository;

    public AnalyticsService(ActivityLogRepository activityRepository, UserRepository userRepository) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
    }

    @Cacheable(value = "analytics", keyGenerator = "analyticsKeyGenerator")
    public AnalyticsResponse get(String email, LocalDate requestedFrom, LocalDate requestedTo) {
        LocalDate to = requestedTo == null ? LocalDate.now() : requestedTo;
        LocalDate from = requestedFrom == null ? to.minusMonths(5).withDayOfMonth(1) : requestedFrom;
        validateRange(from, to);

        Long userId = user(email).getId();
        Map<LocalDate, BigDecimal> dailyTotals = activityRepository
                .aggregateDailyByUserIdAndLogDateBetween(userId, from, to)
                .stream()
                .collect(Collectors.toMap(DailyEmissionResponse::date, DailyEmissionResponse::totalCo2Kg));

        return new AnalyticsResponse(
                from,
                to,
                daily(from, to, dailyTotals),
                weekly(from, to, dailyTotals),
                monthly(from, to, dailyTotals),
                categories(userId, from, to));
    }

    private List<DailyEmissionResponse> daily(
            LocalDate from, LocalDate to, Map<LocalDate, BigDecimal> dailyTotals) {
        List<DailyEmissionResponse> result = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            result.add(new DailyEmissionResponse(date, dailyTotals.getOrDefault(date, BigDecimal.ZERO)));
        }
        return result;
    }

    private List<WeeklyEmissionResponse> weekly(
            LocalDate from, LocalDate to, Map<LocalDate, BigDecimal> dailyTotals) {
        LocalDate firstWeek = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate lastWeek = to.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<WeeklyEmissionResponse> result = new ArrayList<>();
        for (LocalDate week = firstWeek; !week.isAfter(lastWeek); week = week.plusWeeks(1)) {
            BigDecimal total = sum(dailyTotals, week, week.plusDays(6));
            result.add(new WeeklyEmissionResponse(week, total));
        }
        return result;
    }

    private List<MonthlyEmissionResponse> monthly(
            LocalDate from, LocalDate to, Map<LocalDate, BigDecimal> dailyTotals) {
        YearMonth firstMonth = YearMonth.from(from);
        YearMonth lastMonth = YearMonth.from(to);
        List<MonthlyEmissionResponse> result = new ArrayList<>();
        for (YearMonth month = firstMonth; !month.isAfter(lastMonth); month = month.plusMonths(1)) {
            result.add(new MonthlyEmissionResponse(
                    month, sum(dailyTotals, month.atDay(1), month.atEndOfMonth())));
        }
        return result;
    }

    private BigDecimal sum(Map<LocalDate, BigDecimal> dailyTotals, LocalDate from, LocalDate to) {
        return dailyTotals.entrySet().stream()
                .filter(entry -> !entry.getKey().isBefore(from) && !entry.getKey().isAfter(to))
                .map(Map.Entry::getValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<CategoryEmissionResponse> categories(Long userId, LocalDate from, LocalDate to) {
        Map<String, CategoryEmissionResponse> existing = activityRepository
                .aggregateCategoriesByUserIdAndLogDateBetween(userId, from, to)
                .stream()
                .collect(Collectors.toMap(
                        entry -> entry.category().toUpperCase(),
                        Function.identity(),
                        (first, second) -> new CategoryEmissionResponse(
                                first.category(), first.totalCo2Kg())));

        List<CategoryEmissionResponse> result = new ArrayList<>();
        REQUIRED_CATEGORIES.forEach(category -> result.add(existing.getOrDefault(
                category, new CategoryEmissionResponse(category, BigDecimal.ZERO))));
        existing.values().stream()
                .filter(entry -> !REQUIRED_CATEGORIES.contains(entry.category().toUpperCase()))
                .forEach(result::add);
        return result;
    }

    private User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Analytics start date must not be after end date");
        }
    }
}
