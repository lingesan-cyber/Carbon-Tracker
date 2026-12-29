package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.CategoryEmissionResponse;
import com.carbon.carbondet.dto.DailyEmissionResponse;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {
    private static final String EMAIL = "user@example.com";

    @Mock
    private ActivityLogRepository activityRepository;
    @Mock
    private UserRepository userRepository;

    private AnalyticsService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(activityRepository, userRepository);
        user = new User();
        user.setId(7L);
        user.setEmail(EMAIL);
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(activityRepository.aggregateCategoriesByUserIdAndLogDateBetween(
                any(Long.class), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of());
    }

    @Test
    void aggregatesMultipleActivitiesOnTheSameDay() {
        stubDaily(new DailyEmissionResponse(LocalDate.of(2026, 11, 10), new BigDecimal("5.5000")));

        var response = service.get(EMAIL, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10));

        assertThat(response.daily()).containsExactly(
                new DailyEmissionResponse(LocalDate.of(2026, 11, 10), new BigDecimal("5.5000")));
    }

    @Test
    void aggregatesWeeksFromMondayAcrossDifferentWeeks() {
        stubDaily(
                new DailyEmissionResponse(LocalDate.of(2026, 11, 9), new BigDecimal("2")),
                new DailyEmissionResponse(LocalDate.of(2026, 11, 15), new BigDecimal("3")),
                new DailyEmissionResponse(LocalDate.of(2026, 11, 16), new BigDecimal("5")));

        var response = service.get(EMAIL, LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 16));

        assertThat(response.weekly()).extracting("totalCo2Kg")
                .containsExactly(new BigDecimal("5"), new BigDecimal("5"));
        assertThat(response.weekly().get(0).weekStart()).isEqualTo(LocalDate.of(2026, 11, 9));
    }

    @Test
    void aggregatesMonthsAcrossYearBoundary() {
        stubDaily(
                new DailyEmissionResponse(LocalDate.of(2026, 12, 31), new BigDecimal("4")),
                new DailyEmissionResponse(LocalDate.of(2027, 1, 1), new BigDecimal("6")));

        var response = service.get(EMAIL, LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1));

        assertThat(response.monthly()).extracting("totalCo2Kg")
                .containsExactly(new BigDecimal("4"), new BigDecimal("6"));
        assertThat(response.monthly()).extracting("month")
                .containsExactly(java.time.YearMonth.of(2026, 12), java.time.YearMonth.of(2027, 1));
    }

    @Test
    void returnsRequiredZeroCategoriesWhenThereAreNoActivities() {
        stubDaily();

        var response = service.get(EMAIL, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 11));

        assertThat(response.daily()).extracting("totalCo2Kg")
                .containsExactly(BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(response.categories()).extracting("category")
                .containsExactly("TRANSPORTATION", "ENERGY", "FOOD", "SHOPPING");
        assertThat(response.categories()).extracting("totalCo2Kg")
                .containsOnly(BigDecimal.ZERO);
    }

    @Test
    void includesPersistedCategoryTotalsAndAdditionalExistingCategories() {
        stubDaily();
        when(activityRepository.aggregateCategoriesByUserIdAndLogDateBetween(
                7L, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10))).thenReturn(List.of(
                new CategoryEmissionResponse("ENERGY", new BigDecimal("12.50")),
                new CategoryEmissionResponse("WASTE", new BigDecimal("1.25"))));

        var response = service.get(EMAIL, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10));

        assertThat(response.categories()).extracting("category")
                .containsExactly("TRANSPORTATION", "ENERGY", "FOOD", "SHOPPING", "WASTE");
        assertThat(response.categories().get(1).totalCo2Kg()).isEqualByComparingTo("12.50");
        assertThat(response.categories().get(4).totalCo2Kg()).isEqualByComparingTo("1.25");
    }

    @Test
    void filtersByRequestedRangeAndAuthenticatedUser() {
        stubDaily();
        LocalDate from = LocalDate.of(2026, 10, 1);
        LocalDate to = LocalDate.of(2026, 10, 31);

        service.get(EMAIL, from, to);

        verify(activityRepository).aggregateDailyByUserIdAndLogDateBetween(7L, from, to);
        verify(activityRepository).aggregateCategoriesByUserIdAndLogDateBetween(7L, from, to);
    }

    @Test
    void rejectsAnInvalidDateRange() {
        assertThatThrownBy(() -> service.get(
                EMAIL, LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 10)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void neverUsesAnotherUsersActivities() {
        User other = new User();
        other.setId(99L);
        other.setEmail("other@example.com");
        when(userRepository.findByEmail("other@example.com")).thenReturn(Optional.of(other));
        stubDaily();

        service.get("other@example.com", LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10));

        verify(activityRepository).aggregateDailyByUserIdAndLogDateBetween(
                99L, LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 10));
    }

    private void stubDaily(DailyEmissionResponse... rows) {
        lenient().when(activityRepository.aggregateDailyByUserIdAndLogDateBetween(
                any(Long.class), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(rows));
    }
}
