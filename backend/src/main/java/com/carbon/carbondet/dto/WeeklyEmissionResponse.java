package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WeeklyEmissionResponse(LocalDate weekStart, BigDecimal totalCo2Kg) {
}
