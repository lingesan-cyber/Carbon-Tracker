package com.carbon.carbondet;

import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.dto.AnalyticsResponse;
import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.DailyEmissionResponse;
import com.carbon.carbondet.dto.DashboardResponse;
import com.carbon.carbondet.dto.MonthlyEmissionResponse;
import com.carbon.carbondet.dto.WeeklyEmissionResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RedisSerializationTest {

    private final RedisSerializer<Object> serializer = RedisSerializer.json();

    @Test
    @DisplayName("Verify AnalyticsResponse JSON serialization and deserialization")
    void testAnalyticsResponseSerialization() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 12);

        List<DailyEmissionResponse> daily = List.of(
                new DailyEmissionResponse(LocalDate.of(2026, 11, 1), new BigDecimal("12.50")),
                new DailyEmissionResponse(LocalDate.of(2026, 11, 2), new BigDecimal("0.00"))
        );

        List<WeeklyEmissionResponse> weekly = List.of(
                new WeeklyEmissionResponse(LocalDate.of(2026, 10, 26), new BigDecimal("12.50"))
        );

        List<MonthlyEmissionResponse> monthly = List.of(
                new MonthlyEmissionResponse(YearMonth.of(2026, 11), new BigDecimal("12.50"))
        );

        List<CategoryEmissionResponse> categories = List.of(
                new CategoryEmissionResponse("TRANSPORTATION", new BigDecimal("10.00")),
                new CategoryEmissionResponse("FOOD", new BigDecimal("2.50")),
                new CategoryEmissionResponse("ENERGY", BigDecimal.ZERO),
                new CategoryEmissionResponse("SHOPPING", BigDecimal.ZERO)
        );

        AnalyticsResponse original = new AnalyticsResponse(from, to, daily, weekly, monthly, categories);

        byte[] serialized = serializer.serialize(original);
        assertThat(serialized).isNotNull().isNotEmpty();

        Object deserialized = serializer.deserialize(serialized);
        assertThat(deserialized).isNotNull().isInstanceOf(AnalyticsResponse.class);

        AnalyticsResponse restored = (AnalyticsResponse) deserialized;
        assertThat(restored.from()).isEqualTo(from);
        assertThat(restored.to()).isEqualTo(to);
        assertThat(restored.daily()).hasSize(2);
        assertThat(restored.daily().get(0).date()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(restored.daily().get(0).totalCo2Kg()).isEqualByComparingTo(new BigDecimal("12.50"));
        assertThat(restored.weekly()).hasSize(1);
        assertThat(restored.weekly().get(0).weekStart()).isEqualTo(LocalDate.of(2026, 10, 26));
        assertThat(restored.monthly()).hasSize(1);
        assertThat(restored.monthly().get(0).month()).isEqualTo(YearMonth.of(2026, 11));
        assertThat(restored.categories()).hasSize(4);
    }

    @Test
    @DisplayName("Verify DashboardResponse JSON serialization and deserialization")
    void testDashboardResponseSerialization() {
        Map<String, BigDecimal> categories = new LinkedHashMap<>();
        categories.put("TRANSPORTATION", new BigDecimal("45.50"));
        categories.put("FOOD", new BigDecimal("15.20"));

        List<ActivityResponse> recent = List.of(
                new ActivityResponse(
                        101L,
                        "TRANSPORTATION",
                        "petrol_car",
                        new BigDecimal("25.00"),
                        "km",
                        LocalDate.of(2026, 11, 10),
                        new BigDecimal("0.1920"),
                        new BigDecimal("4.8000")
                )
        );

        DashboardResponse original = new DashboardResponse(
                new BigDecimal("60.70"),
                new BigDecimal("4.80"),
                new BigDecimal("30.00"),
                new BigDecimal("60.70"),
                categories,
                recent,
                5L,
                new BigDecimal("12.14")
        );

        byte[] serialized = serializer.serialize(original);
        assertThat(serialized).isNotNull().isNotEmpty();

        Object deserialized = serializer.deserialize(serialized);
        assertThat(deserialized).isNotNull().isInstanceOf(DashboardResponse.class);

        DashboardResponse restored = (DashboardResponse) deserialized;
        assertThat(restored.totalCo2Kg()).isEqualByComparingTo(new BigDecimal("60.70"));
        assertThat(restored.dailyCo2Kg()).isEqualByComparingTo(new BigDecimal("4.80"));
        assertThat(restored.totalActivities()).isEqualTo(5L);
        assertThat(restored.averageCo2Kg()).isEqualByComparingTo(new BigDecimal("12.14"));
        assertThat(restored.categoryWiseEmissions()).containsEntry("TRANSPORTATION", new BigDecimal("45.50"));
        assertThat(restored.recentActivities()).hasSize(1);
        assertThat(restored.recentActivities().get(0).id()).isEqualTo(101L);
    }
}
