package com.carbon.carbondet.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record DashboardResponse(BigDecimal totalCo2Kg, BigDecimal dailyCo2Kg,
                                BigDecimal weeklyCo2Kg, BigDecimal monthlyCo2Kg,
                                Map<String, BigDecimal> categoryWiseEmissions,
                                List<ActivityResponse> recentActivities,
                                long totalActivities, BigDecimal averageCo2Kg) {
}
