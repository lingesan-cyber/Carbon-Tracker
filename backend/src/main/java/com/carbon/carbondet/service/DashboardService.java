package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.dto.DashboardResponse;
import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.LinkedHashMap;

@Service
public class DashboardService {
    private final ActivityLogRepository activityRepository;
    private final UserRepository userRepository;

    public DashboardService(ActivityLogRepository activityRepository, UserRepository userRepository) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
    }

    @Cacheable(value = "dashboard", keyGenerator = "dashboardKeyGenerator")
    public DashboardResponse get(String email) {
        Long userId = userRepository.findByEmail(email).orElseThrow().getId();
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate monthStart = today.withDayOfMonth(1);
        BigDecimal total = activityRepository.sumCo2eByUserId(userId);
        LinkedHashMap<String, BigDecimal> categories = new LinkedHashMap<>();
        for (CategoryEmissionResponse category : activityRepository.aggregateCategoriesByUserId(userId)) {
            categories.put(category.category(), category.totalCo2Kg());
        }
        return new DashboardResponse(total,
                activityRepository.sumCo2eByUserIdAndLogDateBetween(userId, today, today),
                activityRepository.sumCo2eByUserIdAndLogDateBetween(userId, weekStart, today),
                activityRepository.sumCo2eByUserIdAndLogDateBetween(userId, monthStart, today),
                categories,
                activityRepository.findTop5ByUserIdOrderByLogDateDescCreatedAtDesc(userId).stream()
                        .map(ActivityResponse::from)
                        .toList(),
                activityRepository.countByUserId(userId),
                activityRepository.averageCo2eByUserId(userId).setScale(2, RoundingMode.HALF_UP));
    }
}
