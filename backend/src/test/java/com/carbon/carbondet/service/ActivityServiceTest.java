package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ActivityRequest;
import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.EmissionFactor;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.EmissionFactorRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ActivityServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final LocalDate LOG_DATE = LocalDate.of(2026, 11, 10);

    @Mock
    private ActivityLogRepository activityRepository;
    @Mock
    private EmissionFactorRepository factorRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BadgeService badgeService;
    @Mock
    private CacheInvalidationService cacheInvalidationService;
    @Mock
    private GoalProgressService goalProgressService;

    private ActivityService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new ActivityService(activityRepository, factorRepository, userRepository, badgeService, cacheInvalidationService, null, goalProgressService);
        user = new User();
        user.setId(7L);
        user.setEmail(EMAIL);
        user.setName("Test User");
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(activityRepository.save(any(ActivityLog.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @ParameterizedTest(name = "{0} {1} {2} x {3} = {4} kg CO2e")
    @MethodSource("emissionCases")
    void createsActivitiesForAllRequiredCategoriesWithRoundedEmission(
            String category, String activityType, String unit, String quantity, String factorValue,
            String expectedCo2e) {
        EmissionFactor factor = factor(category, activityType, unit, factorValue);
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                category, activityType, unit)).thenReturn(Optional.of(factor));

        ActivityResponse response = service.create(EMAIL,
                request(category, activityType, unit, quantity));

        assertThat(response.co2eKg()).isEqualByComparingTo(expectedCo2e);
        assertThat(response.emissionFactor()).isEqualByComparingTo(factorValue);
        ActivityLog saved = savedActivity();
        assertThat(saved.getEmissionFactorSnapshot()).isEqualByComparingTo(factorValue);
        assertThat(saved.getCo2eKg()).isEqualByComparingTo(expectedCo2e);
        verify(badgeService).awardEligibleBadges(user);
        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    static Stream<Arguments> emissionCases() {
        return Stream.of(
                Arguments.of("TRANSPORTATION", "petrol_car", "km", "12.5", "0.192000", "2.4000"),
                Arguments.of("ENERGY", "grid_electricity", "kWh", "100", "0.385000", "38.5000"),
                Arguments.of("FOOD", "beef_meal", "meals", "2.25", "6.500000", "14.6250"),
                Arguments.of("SHOPPING", "smartphone", "items", "1", "65.000000", "65.0000"),
                Arguments.of("FOOD", "vegan_meal", "meals", "1.23456", "0.650000", "0.8025"));
    }

    @Test
    void createsZeroQuantityWhenServiceIsCalledDirectly() {
        EmissionFactor factor = factor("TRANSPORTATION", "bicycle", "km", "0.000000");
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "TRANSPORTATION", "bicycle", "km")).thenReturn(Optional.of(factor));

        ActivityResponse response = service.create(EMAIL,
                request("TRANSPORTATION", "bicycle", "km", "0"));

        assertThat(response.co2eKg()).isEqualByComparingTo("0.0000");
    }

    @Test
    void calculatesDatabaseMaximumQuantityWithoutNumericOverflow() {
        EmissionFactor factor = factor("TRANSPORTATION", "petrol_car", "km", "0.192000");
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "TRANSPORTATION", "petrol_car", "km")).thenReturn(Optional.of(factor));

        ActivityResponse response = service.create(EMAIL,
                request("TRANSPORTATION", "petrol_car", "km", "9999999999.9999"));

        assertThat(response.co2eKg()).isEqualByComparingTo("1920000000.0000");
    }

    @Test
    void calculatesVeryLargeBigDecimalWithoutFloatingPointOverflow() {
        EmissionFactor factor = factor("SHOPPING", "smartphone", "items", "65.000000");
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "SHOPPING", "smartphone", "items")).thenReturn(Optional.of(factor));

        ActivityResponse response = service.create(EMAIL,
                request("SHOPPING", "smartphone", "items", "100000000000000000000"));

        assertThat(response.co2eKg()).isEqualByComparingTo("6500000000000000000000.0000");
    }

    @Test
    void rejectsUnknownActivityType() {
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "FOOD", "unknown", "meals")).thenReturn(Optional.empty());

        assertBadRequest(() -> service.create(EMAIL, request("FOOD", "unknown", "meals", "1")));
    }

    @Test
    void rejectsUnknownUnit() {
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "ENERGY", "grid_electricity", "unknown")).thenReturn(Optional.empty());

        assertBadRequest(() -> service.create(EMAIL,
                request("ENERGY", "grid_electricity", "unknown", "1")));
    }

    @Test
    void rejectsInactiveExplicitEmissionFactor() {
        EmissionFactor inactive = factor("FOOD", "beef_meal", "meals", "6.500000");
        inactive.setId(91L);
        inactive.setIsActive(false);
        when(factorRepository.findById(91L)).thenReturn(Optional.of(inactive));

        assertBadRequest(() -> service.create(EMAIL,
                new ActivityRequest(91L, "FOOD", "beef_meal", new BigDecimal("1"), "meals", LOG_DATE)));
    }

    @Test
    void rejectsMissingExplicitEmissionFactor() {
        when(factorRepository.findById(999L)).thenReturn(Optional.empty());

        assertBadRequest(() -> service.create(EMAIL,
                new ActivityRequest(999L, "FOOD", "beef_meal", new BigDecimal("1"), "meals", LOG_DATE)));
        verify(factorRepository, never())
                .findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(any(), any(), any());
    }

    @Test
    void updatesActivityAndRecalculatesSnapshotAndCo2e() {
        ActivityLog existing = new ActivityLog();
        existing.setId(12L);
        existing.setUser(user);
        EmissionFactor factor = factor("ENERGY", "grid_electricity", "kWh", "0.385000");
        when(activityRepository.findByIdAndUserId(12L, 7L)).thenReturn(Optional.of(existing));
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "ENERGY", "grid_electricity", "kWh")).thenReturn(Optional.of(factor));

        ActivityResponse response = service.update(EMAIL, 12L,
                request("ENERGY", "grid_electricity", "kWh", "10"));

        assertThat(response.co2eKg()).isEqualByComparingTo("3.8500");
        assertThat(existing.getEmissionFactorSnapshot()).isEqualByComparingTo("0.385000");
        verify(activityRepository).save(existing);
        verify(badgeService).awardEligibleBadges(user);
        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    @Test
    void enforcesActivityOwnershipForReadUpdateAndDelete() {
        when(activityRepository.findByIdAndUserId(12L, 7L)).thenReturn(Optional.empty());
        ActivityRequest request = request("FOOD", "beef_meal", "meals", "1");

        assertNotFound(() -> service.findOne(EMAIL, 12L));
        assertNotFound(() -> service.update(EMAIL, 12L, request));
        assertNotFound(() -> service.delete(EMAIL, 12L));
        verify(activityRepository, never()).delete(any(ActivityLog.class));
        verify(cacheInvalidationService, never()).evictUserCaches(any());
    }

    @Test
    void deletesOwnedActivity() {
        ActivityLog existing = new ActivityLog();
        existing.setId(12L);
        existing.setUser(user);
        when(activityRepository.findByIdAndUserId(12L, 7L)).thenReturn(Optional.of(existing));

        service.delete(EMAIL, 12L);

        verify(activityRepository).delete(existing);
        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    @Test
    void creatingActivityInvalidatesUserCaches() {
        EmissionFactor factor = factor("TRANSPORTATION", "petrol_car", "km", "0.192000");
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "TRANSPORTATION", "petrol_car", "km")).thenReturn(Optional.of(factor));

        service.create(EMAIL, request("TRANSPORTATION", "petrol_car", "km", "15"));

        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    @Test
    void updatingActivityInvalidatesUserCaches() {
        ActivityLog existing = new ActivityLog();
        existing.setId(15L);
        existing.setUser(user);
        EmissionFactor factor = factor("TRANSPORTATION", "petrol_car", "km", "0.192000");
        when(activityRepository.findByIdAndUserId(15L, 7L)).thenReturn(Optional.of(existing));
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "TRANSPORTATION", "petrol_car", "km")).thenReturn(Optional.of(factor));

        service.update(EMAIL, 15L, request("TRANSPORTATION", "petrol_car", "km", "25"));

        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    @Test
    void deletingActivityInvalidatesUserCaches() {
        ActivityLog existing = new ActivityLog();
        existing.setId(18L);
        existing.setUser(user);
        when(activityRepository.findByIdAndUserId(18L, 7L)).thenReturn(Optional.of(existing));

        service.delete(EMAIL, 18L);

        verify(cacheInvalidationService).evictUserCaches(7L);
    }

    @Test
    void createFailsBeforeSaveDoesNotInvalidateCache() {
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "FOOD", "unknown", "meals")).thenReturn(Optional.empty());

        assertBadRequest(() -> service.create(EMAIL, request("FOOD", "unknown", "meals", "1")));
        verify(cacheInvalidationService, never()).evictUserCaches(any());
    }

    @Test
    void updateFailsBeforeSaveDoesNotInvalidateCache() {
        when(activityRepository.findByIdAndUserId(99L, 7L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.update(EMAIL, 99L, request("FOOD", "beef_meal", "meals", "1")));
        verify(cacheInvalidationService, never()).evictUserCaches(any());
    }

    @Test
    void deleteFailsBeforeSaveDoesNotInvalidateCache() {
        when(activityRepository.findByIdAndUserId(99L, 7L)).thenReturn(Optional.empty());

        assertNotFound(() -> service.delete(EMAIL, 99L));
        verify(cacheInvalidationService, never()).evictUserCaches(any());
    }

    @Test
    void createActivity_triggersGoalRecalculationForUser() {
        EmissionFactor factor = factor("TRANSPORTATION", "petrol_car", "km", "0.192000");
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "TRANSPORTATION", "petrol_car", "km")).thenReturn(Optional.of(factor));

        service.create(EMAIL, request("TRANSPORTATION", "petrol_car", "km", "10"));

        verify(goalProgressService).recalculateAllForUser(7L);
    }

    @Test
    void updateActivity_triggersGoalRecalculationForUser() {
        ActivityLog existing = new ActivityLog();
        existing.setId(50L);
        existing.setUser(user);

        EmissionFactor factor = factor("TRANSPORTATION", "petrol_car", "km", "0.192000");
        when(activityRepository.findByIdAndUserId(50L, 7L)).thenReturn(Optional.of(existing));
        when(factorRepository.findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
                "TRANSPORTATION", "petrol_car", "km")).thenReturn(Optional.of(factor));

        service.update(EMAIL, 50L, request("TRANSPORTATION", "petrol_car", "km", "15"));

        verify(goalProgressService).recalculateAllForUser(7L);
    }

    @Test
    void deleteActivity_triggersGoalRecalculationForUser() {
        ActivityLog existing = new ActivityLog();
        existing.setId(50L);
        existing.setUser(user);

        when(activityRepository.findByIdAndUserId(50L, 7L)).thenReturn(Optional.of(existing));

        service.delete(EMAIL, 50L);

        verify(activityRepository).delete(existing);
        verify(goalProgressService).recalculateAllForUser(7L);
    }

    private ActivityLog savedActivity() {
        ArgumentCaptor<ActivityLog> captor = ArgumentCaptor.forClass(ActivityLog.class);
        verify(activityRepository).save(captor.capture());
        return captor.getValue();
    }

    private ActivityRequest request(String category, String activityType, String unit, String quantity) {
        return new ActivityRequest(null, category, activityType, new BigDecimal(quantity), unit, LOG_DATE);
    }

    private EmissionFactor factor(String category, String activityType, String unit, String value) {
        EmissionFactor factor = new EmissionFactor();
        factor.setCategory(category);
        factor.setActivityType(activityType);
        factor.setUnit(unit);
        factor.setKgCo2ePerUnit(new BigDecimal(value));
        factor.setIsActive(true);
        return factor;
    }

    private void assertBadRequest(ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private void assertNotFound(ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
