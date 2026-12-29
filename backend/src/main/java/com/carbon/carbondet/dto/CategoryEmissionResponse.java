package com.carbon.carbondet.dto;

import java.math.BigDecimal;

public record CategoryEmissionResponse(String category, BigDecimal totalCo2Kg) {
}
