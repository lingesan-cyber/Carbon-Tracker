package com.carbon.carbondet.dto;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;

public enum LeaderboardPeriod {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_3_MONTHS("Last 3 Months"),
    ALL_TIME("All Time");

    private final String label;

    LeaderboardPeriod(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public LocalDate getStartDate(LocalDate today) {
        if (today == null) {
            today = LocalDate.now();
        }
        return switch (this) {
            case THIS_MONTH -> today.withDayOfMonth(1);
            case LAST_MONTH -> YearMonth.from(today.minusMonths(1)).atDay(1);
            case LAST_3_MONTHS -> today.minusMonths(3).plusDays(1);
            case ALL_TIME -> LocalDate.of(2000, 1, 1);
        };
    }

    public LocalDate getEndDate(LocalDate today) {
        if (today == null) {
            today = LocalDate.now();
        }
        return switch (this) {
            case THIS_MONTH, LAST_3_MONTHS, ALL_TIME -> today;
            case LAST_MONTH -> YearMonth.from(today.minusMonths(1)).atEndOfMonth();
        };
    }

    public static LeaderboardPeriod fromString(String value) {
        if (value == null || value.isBlank()) {
            return THIS_MONTH;
        }
        try {
            return LeaderboardPeriod.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return THIS_MONTH;
        }
    }
}
