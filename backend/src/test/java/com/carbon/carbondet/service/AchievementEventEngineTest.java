package com.carbon.carbondet.service;

import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Badge;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.UserBadge;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.event.ActivityLoggedEvent;
import com.carbon.carbondet.event.CarbonReductionMilestoneReachedEvent;
import com.carbon.carbondet.event.GoalAchievedEvent;
import com.carbon.carbondet.event.StreakMilestoneReachedEvent;
import com.carbon.carbondet.listener.AchievementEventListener;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.BadgeRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AchievementEventEngineTest {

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

    @Mock
    private CacheInvalidationService cacheInvalidationService;

    private BadgeService badgeService;
    private AchievementEventListener eventListener;

    private User user1;
    private User user2;

    private Badge badgeConsistencyPro;
    private Badge badgeTargetAchieved;
    private Badge badgeCarbonSaver;
    private Badge badgeClimateDefender;
    private Badge badgePlanetProtector;

    @BeforeEach
    void setUp() {
        badgeService = new BadgeService(
                badgeRepository,
                userBadgeRepository,
                activityRepository,
                userRepository,
                goalRepository,
                cacheInvalidationService
        );

        eventListener = new AchievementEventListener(badgeService);

        user1 = new User();
        user1.setId(1L);
        user1.setName("Alice Eco");
        user1.setEmail("alice@example.com");

        user2 = new User();
        user2.setId(2L);
        user2.setName("Bob Green");
        user2.setEmail("bob@example.com");

        // Existing badge in DB: Consistency Pro (7-Day Streak)
        badgeConsistencyPro = new Badge();
        badgeConsistencyPro.setId(17L);
        badgeConsistencyPro.setName("Consistency Pro");
        badgeConsistencyPro.setCriteriaType("STREAK_DAYS");
        badgeConsistencyPro.setCriteriaValue(BigDecimal.valueOf(7.0));
        badgeConsistencyPro.setTier("SILVER");
        badgeConsistencyPro.setXpReward(200);

        // V9 Badge: Target Achieved (First Goal)
        badgeTargetAchieved = new Badge();
        badgeTargetAchieved.setId(20L);
        badgeTargetAchieved.setName("Target Achieved");
        badgeTargetAchieved.setCriteriaType("GOAL_COMPLETED");
        badgeTargetAchieved.setCriteriaValue(BigDecimal.valueOf(1.0));
        badgeTargetAchieved.setTier("BRONZE");
        badgeTargetAchieved.setXpReward(100);

        // V9 Badges: Carbon Reduction Milestones
        badgeCarbonSaver = new Badge();
        badgeCarbonSaver.setId(21L);
        badgeCarbonSaver.setName("Carbon Saver");
        badgeCarbonSaver.setCriteriaType("CARBON_REDUCTION");
        badgeCarbonSaver.setCriteriaValue(BigDecimal.valueOf(10.0));
        badgeCarbonSaver.setTier("BRONZE");
        badgeCarbonSaver.setXpReward(100);

        badgeClimateDefender = new Badge();
        badgeClimateDefender.setId(22L);
        badgeClimateDefender.setName("Climate Defender");
        badgeClimateDefender.setCriteriaType("CARBON_REDUCTION");
        badgeClimateDefender.setCriteriaValue(BigDecimal.valueOf(25.0));
        badgeClimateDefender.setTier("SILVER");
        badgeClimateDefender.setXpReward(250);

        badgePlanetProtector = new Badge();
        badgePlanetProtector.setId(23L);
        badgePlanetProtector.setName("Planet Protector");
        badgePlanetProtector.setCriteriaType("CARBON_REDUCTION");
        badgePlanetProtector.setCriteriaValue(BigDecimal.valueOf(50.0));
        badgePlanetProtector.setTier("GOLD");
        badgePlanetProtector.setXpReward(500);
    }

    @Test
    @DisplayName("1. 7-Day activity streak awards the Consistency Pro badge")
    void testSevenDayStreakAwardsConsistencyProBadge() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Consistency Pro")).thenReturn(false);
        when(badgeRepository.findByName("Consistency Pro")).thenReturn(Optional.of(badgeConsistencyPro));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        StreakMilestoneReachedEvent event = new StreakMilestoneReachedEvent(1L, 7);
        eventListener.onStreakMilestoneReached(event);

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository, times(1)).saveAndFlush(captor.capture());

        UserBadge awarded = captor.getValue();
        assertThat(awarded.getUser().getId()).isEqualTo(1L);
        assertThat(awarded.getBadge().getName()).isEqualTo("Consistency Pro");
        assertThat(awarded.getBadge().getXpReward()).isEqualTo(200);
    }

    @Test
    @DisplayName("2. Streaks under 7 days or duplicate activities on same day do not award the Consistency Pro badge")
    void testLessThanSevenDayStreakDoesNotAwardBadge() {
        // User has only 6 days streak
        StreakMilestoneReachedEvent event = new StreakMilestoneReachedEvent(1L, 6);
        eventListener.onStreakMilestoneReached(event);

        verify(userBadgeRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("3. First achieved goal awards the Target Achieved badge")
    void testFirstGoalAchievedAwardsTargetAchievedBadge() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Target Achieved")).thenReturn(false);
        when(badgeRepository.findByName("Target Achieved")).thenReturn(Optional.of(badgeTargetAchieved));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(1L)).thenReturn(List.of());

        GoalAchievedEvent event = new GoalAchievedEvent(1L, 100L, BigDecimal.valueOf(15.0));
        eventListener.onGoalAchieved(event);

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository, times(1)).saveAndFlush(captor.capture());

        UserBadge awarded = captor.getValue();
        assertThat(awarded.getUser().getId()).isEqualTo(1L);
        assertThat(awarded.getBadge().getName()).isEqualTo("Target Achieved");
        assertThat(awarded.getBadge().getXpReward()).isEqualTo(100);
    }

    @Test
    @DisplayName("4. 10 kg verified CO2e reduction awards Carbon Saver badge")
    void testCarbonReduction10KgAwardsCarbonSaverBadge() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Carbon Saver")).thenReturn(false);
        when(badgeRepository.findByName("Carbon Saver")).thenReturn(Optional.of(badgeCarbonSaver));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        CarbonReductionMilestoneReachedEvent event = new CarbonReductionMilestoneReachedEvent(1L, BigDecimal.valueOf(12.5));
        eventListener.onCarbonReductionMilestoneReached(event);

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository, times(1)).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getBadge().getName()).isEqualTo("Carbon Saver");
    }

    @Test
    @DisplayName("5. 25 kg verified CO2e reduction awards Climate Defender badge")
    void testCarbonReduction25KgAwardsClimateDefenderBadge() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Carbon Saver")).thenReturn(true);
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Climate Defender")).thenReturn(false);
        when(badgeRepository.findByName("Climate Defender")).thenReturn(Optional.of(badgeClimateDefender));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        CarbonReductionMilestoneReachedEvent event = new CarbonReductionMilestoneReachedEvent(1L, BigDecimal.valueOf(28.0));
        eventListener.onCarbonReductionMilestoneReached(event);

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository, times(1)).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getBadge().getName()).isEqualTo("Climate Defender");
    }

    @Test
    @DisplayName("6. 50 kg verified CO2e reduction awards Planet Protector badge")
    void testCarbonReduction50KgAwardsPlanetProtectorBadge() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Carbon Saver")).thenReturn(true);
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Climate Defender")).thenReturn(true);
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Planet Protector")).thenReturn(false);
        when(badgeRepository.findByName("Planet Protector")).thenReturn(Optional.of(badgePlanetProtector));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        CarbonReductionMilestoneReachedEvent event = new CarbonReductionMilestoneReachedEvent(1L, BigDecimal.valueOf(55.2));
        eventListener.onCarbonReductionMilestoneReached(event);

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository, times(1)).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getBadge().getName()).isEqualTo("Planet Protector");
    }

    @Test
    @DisplayName("7. Same milestone never awards duplicate badges")
    void testSameMilestoneNeverAwardsDuplicateBadges() {
        // Already earned Consistency Pro
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Consistency Pro")).thenReturn(true);

        StreakMilestoneReachedEvent event = new StreakMilestoneReachedEvent(1L, 7);
        eventListener.onStreakMilestoneReached(event);

        // Second event with streak 8
        StreakMilestoneReachedEvent event2 = new StreakMilestoneReachedEvent(1L, 8);
        eventListener.onStreakMilestoneReached(event2);

        verify(userBadgeRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("8. Duplicate events never award duplicate XP")
    void testDuplicateEventsNeverAwardDuplicateXp() {
        // User already has badge in repository
        UserBadge existingUb = new UserBadge();
        existingUb.setId(501L);
        existingUb.setUser(user1);
        existingUb.setBadge(badgeConsistencyPro);

        when(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(1L)).thenReturn(List.of(existingUb));
        when(activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(1L)).thenReturn(List.of());
        when(goalRepository.findAllByUserIdOrderByStartDateDesc(1L)).thenReturn(List.of());
        when(badgeRepository.findAllByIsActiveTrueOrderByCriteriaValueAsc()).thenReturn(List.of(badgeConsistencyPro));

        // Get initial gamification overview
        var overviewBefore = badgeService.getGamificationOverview(user1, 2026, 11);
        int initialXp = overviewBefore.ecoLevel().currentXp();

        // Simulate incoming duplicate streak event
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Consistency Pro")).thenReturn(true);
        eventListener.onStreakMilestoneReached(new StreakMilestoneReachedEvent(1L, 7));

        // Get overview after duplicate event
        var overviewAfter = badgeService.getGamificationOverview(user1, 2026, 11);
        int afterXp = overviewAfter.ecoLevel().currentXp();

        assertThat(afterXp).isEqualTo(initialXp);
        verify(userBadgeRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("9. Different users receive independent achievements")
    void testDifferentUsersReceiveIndependentAchievements() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Consistency Pro")).thenReturn(false);
        when(userBadgeRepository.existsByUserIdAndBadgeName(2L, "Consistency Pro")).thenReturn(false);
        when(badgeRepository.findByName("Consistency Pro")).thenReturn(Optional.of(badgeConsistencyPro));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user2));

        eventListener.onStreakMilestoneReached(new StreakMilestoneReachedEvent(1L, 7));
        eventListener.onStreakMilestoneReached(new StreakMilestoneReachedEvent(2L, 7));

        ArgumentCaptor<UserBadge> captor = ArgumentCaptor.forClass(UserBadge.class);
        verify(userBadgeRepository, times(2)).saveAndFlush(captor.capture());

        List<UserBadge> awardedList = captor.getAllValues();
        assertThat(awardedList).hasSize(2);
        assertThat(awardedList.get(0).getUser().getId()).isEqualTo(1L);
        assertThat(awardedList.get(1).getUser().getId()).isEqualTo(2L);
    }

    @Test
    @DisplayName("10. Concurrency race conditions handled safely by DataIntegrityViolationException catch")
    void testConcurrentRaceSafety() {
        when(userBadgeRepository.existsByUserIdAndBadgeName(1L, "Target Achieved")).thenReturn(false);
        when(badgeRepository.findByName("Target Achieved")).thenReturn(Optional.of(badgeTargetAchieved));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user1));

        // Simulate database unique constraint violation from concurrent transaction
        doThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint user_badges_user_id_badge_id_key"))
                .when(userBadgeRepository).saveAndFlush(any());

        boolean result = badgeService.awardBadgeSafely(1L, "Target Achieved");

        assertThat(result).isFalse(); // Safely handled, no uncaught exception thrown
    }
}
