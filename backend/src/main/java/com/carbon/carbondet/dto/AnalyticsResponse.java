package com.carbon.carbondet.dto;

import java.time.LocalDate;
import java.util.List;

public record AnalyticsResponse(
        LocalDate from,
        LocalDate to,
        List<DailyEmissionResponse> daily,
        List<WeeklyEmissionResponse> weekly,
        List<MonthlyEmissionResponse> monthly,
        List<CategoryEmissionResponse> categories) {
}
