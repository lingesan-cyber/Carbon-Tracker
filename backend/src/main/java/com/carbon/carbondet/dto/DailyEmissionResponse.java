package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyEmissionResponse(LocalDate date, BigDecimal totalCo2Kg) {
}
