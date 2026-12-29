package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.GoalBaselineResponse;
import com.carbon.carbondet.dto.GoalSummaryStatsResponse;
import com.carbon.carbondet.dto.WeeklyGoalProgressResponse;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.GoalNotification;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.WeeklyGoalProgress;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.event.GoalAchievedEvent;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.WeeklyGoalProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoalProgressServiceTest {

    @Mock
    private GoalRepository goalRepository;

    @Mock
    private ActivityLogRepository activityRepository;

    @Mock
    private WeeklyGoalProgressRepository weeklyProgressRepository;

    @Mock
    private GoalNotificationRepository notificationRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private GoalProgressService progressService;

    private User testUser;
    private Goal testGoal;

    @BeforeEach
    void setUp() {
        progressService = new GoalProgressService(
                goalRepository,
                activityRepository,
                weeklyProgressRepository,
                notificationRepository,
                eventPublisher,
                null
        );

        testUser = new User();
        testUser.setId(10L);
        testUser.setEmail("user@example.com");

        testGoal = new Goal();
        testGoal.setId(100L);
        testGoal.setUser(testUser);
        testGoal.setTitle("Reduce Carbon Footprint");
        testGoal.setStartDate(LocalDate.now().minusDays(14));
        testGoal.setEndDate(LocalDate.now().plusDays(16));
        testGoal.setDurationDays(30);
        testGoal.setBaselineEmissions(new BigDecimal("200.00"));
        testGoal.setTargetReductionPercentage(new BigDecimal("20.00"));
        testGoal.setStatus(GoalStatus.ACTIVE);
    }

    @Test
    void calculateBaseline_usesHistoricalDatabaseActivities() {
        ActivityLog act1 = new ActivityLog();
        act1.setCo2eKg(new BigDecimal("80.00"));
        ActivityLog act2 = new ActivityLog();
        act2.setCo2eKg(new BigDecimal("70.00"));

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(act1, act2));

        GoalBaselineResponse response = progressService.calculateBaseline(10L, LocalDate.now());

        assertThat(response).isNotNull();
        assertThat(response.baselineEmissions()).isEqualByComparingTo(new BigDecimal("150.00"));
        assertThat(response.activityCount()).isEqualTo(2);
        assertThat(response.dailyAverageEmissions()).isEqualByComparingTo(new BigDecimal("5.00"));
    }

    @Test
    void recalculateGoalProgress_computesWeeklyProgressAndPredictions() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        ActivityLog week1Act = new ActivityLog();
        week1Act.setCo2eKg(new BigDecimal("30.00")); // Below weekly baseline (~46.6kg), achieves target!

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(week1Act));

        progressService.recalculateGoalProgress(testGoal);

        // Verify weekly records saved
        verify(weeklyProgressRepository, times(1)).saveAll(anyList());

        // Verify goal updated
        verify(goalRepository, times(1)).save(testGoal);
        assertThat(testGoal.getTargetEmissions()).isNotNull();
        assertThat(testGoal.getPredictionStatus()).isNotNull();
    }

    @Test
    void getSummaryStats_aggregatesUserGoalsCorrectly() {
        Goal g1 = new Goal();
        g1.setStatus(GoalStatus.ACTIVE);
        g1.setCurrentReductionPercentage(new BigDecimal("20.0"));
        g1.setPredictionStatus("ON_TRACK");

        Goal g2 = new Goal();
        g2.setStatus(GoalStatus.ACTIVE);
        g2.setCurrentReductionPercentage(new BigDecimal("10.0"));
        g2.setPredictionStatus("AT_RISK");

        Goal g3 = new Goal();
        g3.setStatus(GoalStatus.COMPLETED);

        when(goalRepository.findAllByUserIdOrderByStartDateDesc(10L)).thenReturn(List.of(g1, g2, g3));

        GoalSummaryStatsResponse stats = progressService.getSummaryStats(10L);

        assertThat(stats.activeGoals()).isEqualTo(2);
        assertThat(stats.completedGoals()).isEqualTo(1);
        assertThat(stats.goalsAtRisk()).isEqualTo(1);
        assertThat(stats.averageReductionPercentage()).isEqualByComparingTo(new BigDecimal("15.0"));
        assertThat(stats.isNetReduction()).isTrue();
    }

    @Test
    void calculateBaseline_filtersByCategoryWhenSpecified() {
        ActivityLog act1 = new ActivityLog();
        act1.setCategory("TRANSPORTATION");
        act1.setCo2eKg(new BigDecimal("45.00"));

        when(activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), eq("TRANSPORTATION"), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(act1));

        GoalBaselineResponse response = progressService.calculateBaseline(10L, LocalDate.now(), "TRANSPORTATION");

        assertThat(response).isNotNull();
        assertThat(response.baselineEmissions()).isEqualByComparingTo(new BigDecimal("45.00"));
        assertThat(response.activityCount()).isEqualTo(1);
        verify(activityRepository).findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), eq("TRANSPORTATION"), any(LocalDate.class), any(LocalDate.class)
        );
    }

    @Test
    void recalculateGoalProgress_setsInsufficientDataWhenFewerThanThreeActivities() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        ActivityLog singleAct = new ActivityLog();
        singleAct.setCo2eKg(new BigDecimal("20.00"));

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(singleAct));

        progressService.recalculateGoalProgress(testGoal);

        // With only 1 activity, prediction status should be INSUFFICIENT_DATA rather than guessing
        assertThat(testGoal.getPredictionStatus()).isEqualTo("INSUFFICIENT_DATA");
    }

    @Test
    void recalculateGoalProgress_setsOffTrackWhenEmissionsSurgeAboveBaseline() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        // 3 high-emission activities surging daily pace above baseline while cumulative remains <= 160 kg target
        ActivityLog act1 = new ActivityLog();
        act1.setCo2eKg(new BigDecimal("45.00"));
        ActivityLog act2 = new ActivityLog();
        act2.setCo2eKg(new BigDecimal("45.00"));
        ActivityLog act3 = new ActivityLog();
        act3.setCo2eKg(new BigDecimal("45.00"));

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(act1, act2, act3));

        progressService.recalculateGoalProgress(testGoal);

        assertThat(testGoal.getPredictionStatus()).isEqualTo("OFF_TRACK");
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.ACTIVE);
        assertThat(testGoal.getCurrentReductionPercentage()).isLessThan(BigDecimal.ZERO);
    }

    @Test
    void recalculateGoalProgress_evaluatesOneDayGoalImmediatelyWhenActivityDataExists() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        testGoal.setDurationDays(1);
        testGoal.setStartDate(LocalDate.now());
        testGoal.setEndDate(LocalDate.now().plusDays(1));

        ActivityLog singleAct = new ActivityLog();
        singleAct.setCo2eKg(new BigDecimal("2.00"));

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(singleAct));

        progressService.recalculateGoalProgress(testGoal);

        // For 1-day goal with verified data, prediction status should evaluate immediately, not be blocked
        assertThat(testGoal.getPredictionStatus()).isNotEqualTo("INSUFFICIENT_DATA");
        assertThat(testGoal.getHasActivityData()).isTrue();
    }

    @Test
    void recalculateGoalProgress_exactTransportationGoalScenario() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        // Goal: Transportation, Baseline 22 kg, Target 10% (19.8 kg), Duration 1 day
        testGoal.setTitle("goalcheck");
        testGoal.setCategory("Transportation");
        testGoal.setBaselineEmissions(new BigDecimal("22.00"));
        testGoal.setTargetReductionPercentage(new BigDecimal("10.00"));
        testGoal.setDurationDays(1);
        testGoal.setStartDate(LocalDate.now());
        testGoal.setEndDate(LocalDate.now().plusDays(1));

        // Two activities logged: EV (4.98) and Petrol (24.19)
        ActivityLog evAct = new ActivityLog();
        evAct.setCategory("TRANSPORTATION");
        evAct.setCo2eKg(new BigDecimal("4.98"));

        ActivityLog petrolAct = new ActivityLog();
        petrolAct.setCategory("TRANSPORTATION");
        petrolAct.setCo2eKg(new BigDecimal("24.19"));

        when(activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), eq("Transportation"), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(evAct, petrolAct));

        progressService.recalculateGoalProgress(testGoal);

        // Verify goal state: cumulative 29.17 > 19.80 target before deadline marks FAILED
        assertThat(testGoal.getHasActivityData()).isTrue();
        assertThat(testGoal.getCurrentEmissions()).isEqualByComparingTo(new BigDecimal("29.17"));
        // (22.00 - 29.17) / 22.00 * 100 = -32.59% -> -32.6%
        assertThat(testGoal.getCurrentReductionPercentage()).isEqualByComparingTo(new BigDecimal("-32.6"));
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.FAILED);
        assertThat(testGoal.getPredictionStatus()).isEqualTo("FAILED");

        // Verify GoalResponse mapping
        com.carbon.carbondet.dto.GoalResponse response = com.carbon.carbondet.dto.GoalResponse.from(testGoal);
        assertThat(response.hasActivityData()).isTrue();
        assertThat(response.isEmissionIncrease()).isTrue();
        assertThat(response.currentEmissions()).isEqualByComparingTo(new BigDecimal("29.17"));
        assertThat(response.currentReductionPercentage()).isEqualByComparingTo(new BigDecimal("-32.6"));
        assertThat(response.completionPercentage()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void recalculateGoalProgress_preservesAwaitingDataWhenNoActivitiesExist() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        testGoal.setCategory("Transportation");
        when(activityRepository.findAllByUserIdAndCategoryIgnoreCaseAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), eq("Transportation"), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of());

        progressService.recalculateGoalProgress(testGoal);

        assertThat(testGoal.getHasActivityData()).isFalse();
        assertThat(testGoal.getCurrentEmissions()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(testGoal.getPredictionStatus()).isEqualTo("INSUFFICIENT_DATA");

        com.carbon.carbondet.dto.GoalResponse response = com.carbon.carbondet.dto.GoalResponse.from(testGoal);
        assertThat(response.hasActivityData()).isFalse();
        assertThat(response.currentEmissions()).isNull();
        assertThat(response.completionPercentage()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void getNotifications_returnsRepositoryDtoProjections() {
        com.carbon.carbondet.dto.GoalNotificationResponse notifDto = new com.carbon.carbondet.dto.GoalNotificationResponse(
                1L, 100L, "Cut Commute Carbon", "INFO", "Goal deadline approaching", "key1", false, null
        );
        when(notificationRepository.findNotificationResponsesByUserId(10L)).thenReturn(List.of(notifDto));

        List<com.carbon.carbondet.dto.GoalNotificationResponse> result = progressService.getNotifications(10L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).goalTitle()).isEqualTo("Cut Commute Carbon");
        assertThat(result.get(0).goalId()).isEqualTo(100L);
        verify(notificationRepository).findNotificationResponsesByUserId(10L);
    }

    @Test
    void markNotificationRead_delegatesToRepositoryModifyingQuery() {
        progressService.markNotificationRead(10L, 5L);
        verify(notificationRepository).markAsReadByIdAndUserId(10L, 5L);
    }

    @Test
    void markAllNotificationsRead_delegatesToRepositoryModifyingQuery() {
        progressService.markAllNotificationsRead(10L);
        verify(notificationRepository).markAllAsReadByUserId(10L);
    }

    @Test
    void recalculateGoalProgress_excludesPreGoalCreationActivitiesLoggedEarlierSameDay() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        java.time.OffsetDateTime goalStartedAt = java.time.OffsetDateTime.now();
        testGoal.setStartDate(LocalDate.now());
        testGoal.setEndDate(LocalDate.now().plusDays(30));
        testGoal.setDurationDays(30);
        testGoal.setBaselineEmissions(new BigDecimal("22.30"));
        testGoal.setTargetReductionPercentage(new BigDecimal("31.0"));
        testGoal.setStartedAt(goalStartedAt);

        ActivityLog historicalToday = new ActivityLog();
        historicalToday.setLogDate(LocalDate.now());
        historicalToday.setCo2eKg(new BigDecimal("22.30"));
        historicalToday.setCreatedAt(goalStartedAt.minusHours(3));

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(historicalToday));

        progressService.recalculateGoalProgress(testGoal);

        assertThat(testGoal.getHasActivityData()).isFalse();
        assertThat(testGoal.getCurrentEmissions()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(testGoal.getPredictionStatus()).isEqualTo("INSUFFICIENT_DATA");
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.ACTIVE);

        com.carbon.carbondet.dto.GoalResponse response = com.carbon.carbondet.dto.GoalResponse.from(testGoal);
        assertThat(response.currentEmissions()).isNull();
        assertThat(response.progressPercent()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.predictionStatus()).isEqualTo("INSUFFICIENT_DATA");
    }

    @Test
    void recalculateGoalProgress_includesOnlyPostStartActivitiesAndMarksCompletedOrFailedCorrectly() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        java.time.OffsetDateTime goalStartedAt = java.time.OffsetDateTime.now().minusDays(5);
        testGoal.setStartDate(LocalDate.now().minusDays(5));
        testGoal.setEndDate(LocalDate.now().plusDays(25));
        testGoal.setDurationDays(30);
        testGoal.setBaselineEmissions(new BigDecimal("22.30"));
        testGoal.setTargetReductionPercentage(new BigDecimal("31.0"));
        testGoal.setStartedAt(goalStartedAt);

        ActivityLog preGoal = new ActivityLog();
        preGoal.setLogDate(LocalDate.now().minusDays(5));
        preGoal.setCo2eKg(new BigDecimal("22.30"));
        preGoal.setCreatedAt(goalStartedAt.minusHours(2));

        ActivityLog post1 = new ActivityLog();
        post1.setLogDate(LocalDate.now().minusDays(4));
        post1.setCo2eKg(new BigDecimal("0.40"));
        post1.setCreatedAt(goalStartedAt.plusDays(1));

        ActivityLog post2 = new ActivityLog();
        post2.setLogDate(LocalDate.now().minusDays(2));
        post2.setCo2eKg(new BigDecimal("0.40"));
        post2.setCreatedAt(goalStartedAt.plusDays(3));

        ActivityLog post3 = new ActivityLog();
        post3.setLogDate(LocalDate.now());
        post3.setCo2eKg(new BigDecimal("0.40"));
        post3.setCreatedAt(goalStartedAt.plusDays(5));

        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(preGoal, post1, post2, post3));

        progressService.recalculateGoalProgress(testGoal);

        // Only the 3 post-creation logs (1.20 kg across 6 days = 0.20/day -> 6.00 kg 30d run-rate) contribute
        assertThat(testGoal.getHasActivityData()).isTrue();
        assertThat(testGoal.getCurrentEmissions()).isEqualByComparingTo(new BigDecimal("6.00"));
        assertThat(testGoal.getPredictionStatus()).isEqualTo("ON_TRACK");
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.ACTIVE);
    }

    @Test
    void getSummaryStats_ignoresAchievedReductionForGoalsWithoutPostStartActivityData() {
        Goal newGoalNoData = new Goal();
        newGoalNoData.setStatus(GoalStatus.ACTIVE);
        newGoalNoData.setHasActivityData(false);
        newGoalNoData.setBaselineEmissions(new BigDecimal("22.30"));
        newGoalNoData.setTargetEmissions(new BigDecimal("15.40"));
        newGoalNoData.setCurrentEmissions(BigDecimal.ZERO);
        newGoalNoData.setCurrentReductionPercentage(BigDecimal.ZERO);
        newGoalNoData.setPredictionStatus("INSUFFICIENT_DATA");

        when(goalRepository.findAllByUserIdOrderByStartDateDesc(10L)).thenReturn(List.of(newGoalNoData));

        GoalSummaryStatsResponse stats = progressService.getSummaryStats(10L);
        assertThat(stats.totalAchievedReductionKg()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(stats.goalsAtRisk()).isZero();
    }

    @Test
    void oneDayGoalAchievingTargetBeforeDeadlineRemainsActiveAndCompletesOnlyAtDeadline() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        // Baseline 17.4 kg, Target ~12.50 kg (28.16% cut), Duration 1 day (deadline tomorrow)
        testGoal.setBaselineEmissions(new BigDecimal("17.40"));
        testGoal.setTargetReductionPercentage(new BigDecimal("28.16"));
        testGoal.setDurationDays(1);
        testGoal.setStartDate(LocalDate.now());
        testGoal.setEndDate(LocalDate.now().plusDays(1));
        testGoal.setStatus(GoalStatus.ACTIVE);

        ActivityLog earlyLog = new ActivityLog();
        earlyLog.setLogDate(LocalDate.now());
        earlyLog.setCo2eKg(new BigDecimal("12.00"));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(earlyLog));

        // Scenario A (before deadline): remains ACTIVE, NO GoalAchievedEvent
        progressService.recalculateGoalProgress(testGoal);
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.ACTIVE);
        assertThat(testGoal.getCompletedAt()).isNull();
        verify(eventPublisher, never()).publishEvent(any(GoalAchievedEvent.class));

        // Scenario A (at deadline): cumulative 12.00 <= 12.50 -> COMPLETED, event published ONCE
        testGoal.setStartDate(LocalDate.now().minusDays(1));
        testGoal.setEndDate(LocalDate.now());
        progressService.recalculateGoalProgress(testGoal);

        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.COMPLETED);
        assertThat(testGoal.getPredictionStatus()).isEqualTo("ACHIEVED");
        assertThat(testGoal.getCompletedAt()).isNotNull();
        verify(eventPublisher, times(1)).publishEvent(any(GoalAchievedEvent.class));

        // Re-evaluating an already COMPLETED goal does not recalculate or emit duplicate events
        progressService.recalculateGoalProgress(testGoal);
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.COMPLETED);
        verify(eventPublisher, times(1)).publishEvent(any(GoalAchievedEvent.class));
    }

    @Test
    void oneDayGoalExceedingTargetBeforeDeadlineOrAtDeadlineFailsAndIsNeverReopened() {
        when(weeklyProgressRepository.findByGoalIdAndWeekNumber(eq(100L), anyInt()))
                .thenReturn(Optional.empty());

        testGoal.setBaselineEmissions(new BigDecimal("17.40"));
        testGoal.setTargetReductionPercentage(new BigDecimal("28.16"));
        testGoal.setDurationDays(1);
        testGoal.setStartDate(LocalDate.now());
        testGoal.setEndDate(LocalDate.now().plusDays(1));
        testGoal.setStatus(GoalStatus.ACTIVE);

        ActivityLog exceedLog = new ActivityLog();
        exceedLog.setLogDate(LocalDate.now());
        exceedLog.setCo2eKg(new BigDecimal("13.00"));
        when(activityRepository.findAllByUserIdAndLogDateBetweenOrderByLogDateDescCreatedAtDesc(
                eq(10L), any(LocalDate.class), any(LocalDate.class)
        )).thenReturn(List.of(exceedLog));

        // Scenario B: 13.00 > 12.50 before deadline -> FAILED immediately, no completion event
        progressService.recalculateGoalProgress(testGoal);
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.FAILED);
        assertThat(testGoal.getPredictionStatus()).isEqualTo("FAILED");
        verify(eventPublisher, never()).publishEvent(any(GoalAchievedEvent.class));

        // Re-evaluating an already FAILED goal returns early without reopening or recalculating
        progressService.recalculateGoalProgress(testGoal);
        assertThat(testGoal.getStatus()).isEqualTo(GoalStatus.FAILED);
        verify(goalRepository, times(1)).save(testGoal);
        verify(eventPublisher, never()).publishEvent(any(GoalAchievedEvent.class));
    }
}
