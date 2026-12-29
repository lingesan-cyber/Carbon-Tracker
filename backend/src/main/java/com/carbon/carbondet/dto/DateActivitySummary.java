package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DateActivitySummary(
        LocalDate date,
        long activityCount,
        BigDecimal totalCo2eKg,
        List<String> categories
) {}
