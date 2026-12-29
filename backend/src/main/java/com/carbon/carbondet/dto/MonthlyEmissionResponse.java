package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.time.YearMonth;

public record MonthlyEmissionResponse(YearMonth month, BigDecimal totalCo2Kg) {
}
