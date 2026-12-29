package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Badge;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.UserBadge;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.BadgeRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BadgeServiceTest {

    @Mock
    private BadgeRepository badgeRepository;

    @Mock
    private UserBadgeRepository userBadgeRepository;

    @Mock
    private ActivityLogRepository activityRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private GoalRepository goalRepository;

    private BadgeService badgeService;

    private User testUser;
    private Badge badgeFirstStep;
    private Badge badgeStreakStarter;
    private Badge badgeCommuteHero;

    @BeforeEach
    void setUp() {
        badgeService = new BadgeService(
                badgeRepository,
                userBadgeRepository,
                activityRepository,
                userRepository,
                goalRepository
        );

        testUser = new User();
        testUser.setId(1L);
        testUser.setName("Eco Tester");
        testUser.setEmail("tester@example.com");

        badgeFirstStep = new Badge();
        badgeFirstStep.setId(101L);
        badgeFirstStep.setName("First Step");
        badgeFirstStep.setDescription("Log your first carbon activity.");
        badgeFirstStep.setIcon("Footprints");
        badgeFirstStep.setCriteriaType("TOTAL_ACTIVITIES");
        badgeFirstStep.setCriteriaValue(BigDecimal.valueOf(1));
        badgeFirstStep.setTier("BRONZE");
        badgeFirstStep.setCategory("GENERAL");
        badgeFirstStep.setXpReward(50);
        badgeFirstStep.setIsActive(true);

        badgeStreakStarter = new Badge();
        badgeStreakStarter.setId(102L);
        badgeStreakStarter.setName("Streak Starter");
        badgeStreakStarter.setDescription("Maintain a 3-day streak.");
        badgeStreakStarter.setIcon("Flame");
        badgeStreakStarter.setCriteriaType("STREAK_DAYS");
        badgeStreakStarter.setCriteriaValue(BigDecimal.valueOf(3));
        badgeStreakStarter.setTier("BRONZE");
        badgeStreakStarter.setCategory("STREAK");
        badgeStreakStarter.setXpReward(75);
        badgeStreakStarter.setIsActive(true);

        badgeCommuteHero = new Badge();
        badgeCommuteHero.setId(103L);
        badgeCommuteHero.setName("Commute Hero");
        badgeCommuteHero.setDescription("Log 5 transit commutes.");
        badgeCommuteHero.setIcon("Train");
        badgeCommuteHero.setCriteriaType("TRANSPORTATION_ACTIVITIES");
        badgeCommuteHero.setCriteriaValue(BigDecimal.valueOf(5));
        badgeCommuteHero.setTier("BRONZE");
        badgeCommuteHero.setCategory("TRANSPORTATION");
        badgeCommuteHero.setXpReward(100);
        badgeCommuteHero.setIsActive(true);
    }

    @Test
    void getGamificationOverview_whenNewUserWithZeroActivities_returnsEcoBeginnerAndClosestChallenge() {
        when(badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc())
                .thenReturn(List.of(badgeFirstStep, badgeStreakStarter, badgeCommuteHero));
        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(1L))
                .thenReturn(List.of());
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(1L))
                .thenReturn(List.of());
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(1L))
                .thenReturn(List.of());

        GamificationOverviewResponse overview = badgeService.getGamificationOverview(testUser, 2026, 11);

        assertThat(overview).isNotNull();
        // Eco level
        assertThat(overview.ecoLevel().levelNumber()).isEqualTo(1);
        assertThat(overview.ecoLevel().levelName()).isEqualTo("Eco Beginner");
        assertThat(overview.ecoLevel().currentXp()).isZero();
        assertThat(overview.ecoLevel().nextLevelXp()).isEqualTo(300);
        assertThat(overview.ecoLevel().progressPercentage()).isZero();

        // Next Challenge should automatically be First Step (0 of 1)
        assertThat(overview.nextChallenge()).isNotNull();
        assertThat(overview.nextChallenge().badge().name()).isEqualTo("First Step");
        assertThat(overview.nextChallenge().remainingRequired()).isEqualByComparingTo(BigDecimal.ONE);

        // Daily missions: all 0/1 completed
        assertThat(overview.dailyMissions()).hasSize(4);
        assertThat(overview.dailyMissions().stream().allMatch(m -> !m.completed())).isTrue();

        // Streak calendar
        assertThat(overview.streakCalendar().currentStreak()).isZero();
        assertThat(overview.streakCalendar().longestStreak()).isZero();
        assertThat(overview.streakCalendar().activeDates()).isEmpty();

        // Stats
        assertThat(overview.stats().totalValidActivities()).isZero();
        assertThat(overview.stats().unlockedBadgesCount()).isZero();
    }

    @Test
    void getGamificationOverview_withActivitiesAndStreak_calculatesXpAndAwardsBadges() {
        LocalDate today = LocalDate.now();
        ActivityLog act1 = new ActivityLog();
        act1.setId(1L);
        act1.setUser(testUser);
        act1.setLogDate(today);
        act1.setCategory("TRANSPORTATION");
        act1.setActivityType("bus_ride");
        act1.setCo2eKg(BigDecimal.valueOf(1.5));

        ActivityLog act2 = new ActivityLog();
        act2.setId(2L);
        act2.setUser(testUser);
        act2.setLogDate(today.minusDays(1));
        act2.setCategory("ENERGY");
        act2.setActivityType("grid_electricity");
        act2.setCo2eKg(BigDecimal.valueOf(2.0));

        ActivityLog act3 = new ActivityLog();
        act3.setId(3L);
        act3.setUser(testUser);
        act3.setLogDate(today.minusDays(2));
        act3.setCategory("FOOD");
        act3.setActivityType("vegetarian_meal");
        act3.setCo2eKg(BigDecimal.valueOf(0.8));

        List<ActivityLog> logs = List.of(act1, act2, act3);

        when(badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc())
                .thenReturn(List.of(badgeFirstStep, badgeStreakStarter, badgeCommuteHero));
        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(1L))
                .thenReturn(logs);
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(1L))
                .thenReturn(List.of());

        // First call to userBadgeRepository returns empty, save awards First Step and Streak Starter
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(1L))
                .thenReturn(new ArrayList<>())
                .thenAnswer(inv -> {
                    UserBadge ub1 = new UserBadge();
                    ub1.setId(10L);
                    ub1.setUser(testUser);
                    ub1.setBadge(badgeFirstStep);
                    ub1.setEarnedAt(OffsetDateTime.now());

                    UserBadge ub2 = new UserBadge();
                    ub2.setId(11L);
                    ub2.setUser(testUser);
                    ub2.setBadge(badgeStreakStarter);
                    ub2.setEarnedAt(OffsetDateTime.now());

                    return List.of(ub1, ub2);
                });

        GamificationOverviewResponse overview = badgeService.getGamificationOverview(testUser, today.getYear(), today.getMonthValue());

        assertThat(overview).isNotNull();
        // 3 consecutive days = streak of 3
        assertThat(overview.streakCalendar().currentStreak()).isEqualTo(3);
        assertThat(overview.streakCalendar().longestStreak()).isEqualTo(3);

        // Daily missions for today: transit mission completed and streak keeper completed
        DailyMissionResponse transitMission = overview.dailyMissions().stream()
                .filter(m -> "mission_transit".equals(m.id()))
                .findFirst().orElseThrow();
        assertThat(transitMission.completed()).isTrue();

        DailyMissionResponse streakMission = overview.dailyMissions().stream()
                .filter(m -> "mission_streak".equals(m.id()))
                .findFirst().orElseThrow();
        assertThat(streakMission.completed()).isTrue();

        // Check XP:
        // Badges: 50 (First Step) + 75 (Streak Starter) = 125
        // Activities: 3 * 10 = 30
        // Missions today: 25 (transit) + 15 (streak) = 40
        // Streak bonus: 3 * 15 = 45
        // Total = 125 + 30 + 40 + 45 = 240 XP
        assertThat(overview.ecoLevel().currentXp()).isEqualTo(240);
        assertThat(overview.ecoLevel().levelName()).isEqualTo("Eco Beginner");
        assertThat(overview.ecoLevel().xpToNextLevel()).isEqualTo(60);

        // Next challenge should be Commute Hero (1/5 transit commutes)
        assertThat(overview.nextChallenge()).isNotNull();
        assertThat(overview.nextChallenge().badge().name()).isEqualTo("Commute Hero");
        assertThat(overview.nextChallenge().currentProgress()).isEqualByComparingTo(BigDecimal.ONE);
        assertThat(overview.nextChallenge().requiredProgress()).isEqualByComparingTo(BigDecimal.valueOf(5));
        assertThat(overview.nextChallenge().remainingRequired()).isEqualByComparingTo(BigDecimal.valueOf(4));
    }

    @Test
    void awardEligibleBadges_doesNotAwardDuplicates() {
        ActivityLog act1 = new ActivityLog();
        act1.setId(1L);
        act1.setUser(testUser);
        act1.setLogDate(LocalDate.now());
        act1.setCategory("TRANSPORTATION");
        act1.setCo2eKg(BigDecimal.ONE);

        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(1L))
                .thenReturn(List.of(act1));
        when(badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc())
                .thenReturn(List.of(badgeFirstStep));

        // User already has First Step
        UserBadge existing = new UserBadge();
        existing.setId(99L);
        existing.setUser(testUser);
        existing.setBadge(badgeFirstStep);
        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(1L))
                .thenReturn(List.of(existing));

        badgeService.awardEligibleBadges(testUser);

        // Verify save was never called because user already has this badge
        verify(userBadgeRepository, never()).save(any(UserBadge.class));
    }
}
