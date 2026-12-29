package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Badge;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.entity.UserBadge;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LeaderboardServiceTest {

    @Mock
    private ActivityLogRepository activityLogRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserBadgeRepository userBadgeRepository;

    @Mock
    private BadgeService badgeService;

    private LeaderboardService leaderboardService;

    private User currentUser;

    @BeforeEach
    void setUp() {
        leaderboardService = new LeaderboardService(activityLogRepository, userRepository, userBadgeRepository, badgeService);
        leaderboardService.setMinCohortThreshold(3);

        currentUser = new User();
        currentUser.setId(1L);
        currentUser.setName("Eco Champion User");
        currentUser.setEmail("champion@carbon.local");
        currentUser.setRole(Role.USER);
        currentUser.setActive(true);
    }

    @Test
    @DisplayName("Should correctly calculate competition ranking (1, 2, 2, 4) with lower emissions = higher rank")
    void testCompetitionRankingWithTies() {
        // User 2: 10.0 kg (Rank 1)
        // User 1 (current): 20.0 kg (Rank 2)
        // User 3: 20.0 kg (Rank 2 - tie)
        // User 4: 50.0 kg (Rank 4)
        List<Object[]> totals = List.of(
                new Object[]{2L, new BigDecimal("10.00")},
                new Object[]{1L, new BigDecimal("20.00")},
                new Object[]{3L, new BigDecimal("20.00")},
                new Object[]{4L, new BigDecimal("50.00")}
        );

        when(activityLogRepository.sumCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(totals);
        when(activityLogRepository.sumCategoryCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        User user2 = new User(); user2.setId(2L); user2.setName("User Two");
        User user3 = new User(); user3.setId(3L); user3.setName("User Three");
        User user4 = new User(); user4.setId(4L); user4.setName("User Four");

        when(userRepository.findAllById(anySet())).thenReturn(List.of(currentUser, user2, user3, user4));

        GamificationOverviewResponse mockGamification = createMockGamification();
        when(badgeService.getGamificationOverview(eq(currentUser), any(), any())).thenReturn(mockGamification);

        LeaderboardOverviewResponse response = leaderboardService.getLeaderboardOverview("THIS_MONTH", currentUser);

        assertThat(response).isNotNull();
        assertThat(response.totalEligibleUsers()).isEqualTo(4);
        assertThat(response.myPerformance().rank()).isEqualTo(2); // Current user is tied for Rank 2
        assertThat(response.myPerformance().carbonFootprint()).isEqualByComparingTo("20.00");

        // Verify Top Leaders competition ranks: 1, 2, 2, 4 and real user identities
        List<LeaderboardUserRankResponse> leaders = response.topLeaders();
        assertThat(leaders).hasSize(4);
        assertThat(leaders.get(0).rank()).isEqualTo(1); // User 2 (10 kg)
        assertThat(leaders.get(0).userId()).isEqualTo(2L);
        assertThat(leaders.get(0).displayName()).isEqualTo("User Two");
        assertThat(leaders.get(0).isCurrentUser()).isFalse();

        assertThat(leaders.get(1).rank()).isEqualTo(2); // 20 kg
        assertThat(leaders.get(1).userId()).isEqualTo(1L);
        assertThat(leaders.get(1).displayName()).isEqualTo("Eco Champion User");
        assertThat(leaders.get(1).isCurrentUser()).isTrue();

        assertThat(leaders.get(2).rank()).isEqualTo(2); // 20 kg
        assertThat(leaders.get(2).userId()).isEqualTo(3L);
        assertThat(leaders.get(2).displayName()).isEqualTo("User Three");
        assertThat(leaders.get(2).isCurrentUser()).isFalse();

        assertThat(leaders.get(3).rank()).isEqualTo(4); // User 4 (50 kg)
        assertThat(leaders.get(3).userId()).isEqualTo(4L);
        assertThat(leaders.get(3).displayName()).isEqualTo("User Four");
        assertThat(leaders.get(3).isCurrentUser()).isFalse();
    }

    @Test
    @DisplayName("Should accurately calculate community average, top 10% benchmark, and percentile")
    void testAveragesAndPercentiles() {
        // 10 users with footprints: 10, 20, 30, 40, 50, 60, 70, 80, 90, 100
        // Current user is User 3 (30 kg)
        // Total = 550, Community Average = 55.0
        // Top 10% count = 1 -> Top 10% average = 10.0
        // Users with higher emissions than 30 kg = 7 (40, 50, 60, 70, 80, 90, 100)
        // Percentile = 7 / 10 * 100 = 70.0%
        List<Object[]> totals = new ArrayList<>();
        totals.add(new Object[]{1L, new BigDecimal("30.00")}); // current user
        for (long i = 2; i <= 10; i++) {
            BigDecimal val = (i == 3) ? new BigDecimal("20.00") : BigDecimal.valueOf(i * 10);
            totals.add(new Object[]{i, val});
        }

        when(activityLogRepository.sumCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(totals);
        when(activityLogRepository.sumCategoryCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());

        when(userRepository.findAllById(anySet())).thenReturn(List.of(currentUser));
        when(badgeService.getGamificationOverview(eq(currentUser), any(), any())).thenReturn(createMockGamification());

        LeaderboardOverviewResponse response = leaderboardService.getLeaderboardOverview("THIS_MONTH", currentUser);

        assertThat(response.totalEligibleUsers()).isEqualTo(10);
        assertThat(response.cohortThresholdMet()).isTrue();
        assertThat(response.benchmark().communityAverage()).isEqualByComparingTo("56.00");
        assertThat(response.benchmark().top10Average()).isEqualByComparingTo("20.00"); // lowest in cohort is 20.00
        assertThat(response.myPerformance().percentile()).isEqualTo(70.0);
        assertThat(response.benchmark().insightMessage()).contains("lower than the community average");
    }

    @Test
    @DisplayName("Should display actual registered user names, map DB user IDs, and mark current user without anonymous aliases")
    void testRealUserNamesAndIdentityMapping() {
        User user2 = new User();
        user2.setId(205L);
        user2.setName("Alice Morgan");
        user2.setEmail("alice.morgan@carbon.local");
        user2.setRole(Role.USER);
        user2.setActive(true);

        User zeroActivityUser = new User();
        zeroActivityUser.setId(308L);
        zeroActivityUser.setName("Priya Sharma");
        zeroActivityUser.setEmail("priya.sharma@carbon.local");
        zeroActivityUser.setRole(Role.USER);
        zeroActivityUser.setActive(true);

        when(userRepository.findByRoleAndActiveTrue(Role.USER))
                .thenReturn(List.of(currentUser, user2, zeroActivityUser));

        List<Object[]> totals = List.of(
                new Object[]{205L, new BigDecimal("12.50")},
                new Object[]{1L, new BigDecimal("20.00")}
        );
        when(activityLogRepository.sumCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(totals);
        when(activityLogRepository.sumCategoryCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());
        when(badgeService.getGamificationOverview(eq(currentUser), any(), any())).thenReturn(createMockGamification());

        LeaderboardOverviewResponse response = leaderboardService.getLeaderboardOverview("THIS_MONTH", currentUser);

        List<LeaderboardUserRankResponse> leaders = response.topLeaders();
        assertThat(leaders).hasSize(3);

        // Rank 1: zero-activity user with 0.00 kg and real DB name/ID
        assertThat(leaders.get(0).userId()).isEqualTo(308L);
        assertThat(leaders.get(0).displayName()).isEqualTo("Priya Sharma");
        assertThat(leaders.get(0).carbonFootprint()).isEqualByComparingTo("0.00");
        assertThat(leaders.get(0).isCurrentUser()).isFalse();

        // Rank 2: Alice Morgan
        assertThat(leaders.get(1).userId()).isEqualTo(205L);
        assertThat(leaders.get(1).displayName()).isEqualTo("Alice Morgan");
        assertThat(leaders.get(1).carbonFootprint()).isEqualByComparingTo("12.50");
        assertThat(leaders.get(1).isCurrentUser()).isFalse();

        // Rank 3: Current user (exact users.name without " (You)", identified by isCurrentUser)
        assertThat(leaders.get(2).userId()).isEqualTo(1L);
        assertThat(leaders.get(2).displayName()).isEqualTo("Eco Champion User");
        assertThat(leaders.get(2).carbonFootprint()).isEqualByComparingTo("20.00");
        assertThat(leaders.get(2).isCurrentUser()).isTrue();

        // Never expose emails or generated alias patterns
        assertThat(leaders).allSatisfy(leader -> {
            assertThat(leader.displayName()).doesNotContain("@");
            assertThat(leader.displayName()).doesNotContain("(You)");
            assertThat(leader.displayName()).doesNotMatch(".*#[0-9]{3}$");
        });
    }

    @Test
    @DisplayName("Should detect when cohort threshold is not met")
    void testMinimumCohortThresholdFlag() {
        leaderboardService.setMinCohortThreshold(10);

        List<Object[]> totals = List.of(
                new Object[]{1L, new BigDecimal("15.00")},
                new Object[]{2L, new BigDecimal("25.00")}
        );

        when(activityLogRepository.sumCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(totals);
        when(activityLogRepository.sumCategoryCo2eGroupedByUserIdBetween(any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Collections.emptyList());
        when(userRepository.findAllById(anySet())).thenReturn(List.of(currentUser));
        when(badgeService.getGamificationOverview(eq(currentUser), any(), any())).thenReturn(createMockGamification());

        LeaderboardOverviewResponse response = leaderboardService.getLeaderboardOverview("THIS_MONTH", currentUser);

        assertThat(response.totalEligibleUsers()).isEqualTo(2);
        assertThat(response.cohortThresholdMet()).isFalse();
        assertThat(response.minCohortThreshold()).isEqualTo(10);
    }

    @Test
    @DisplayName("Should support ALL_TIME time-period filter querying cumulative stats")
    void testAllTimePeriodFiltering() {
        List<Object[]> totals = Collections.singletonList(
                new Object[]{1L, new BigDecimal("120.00")}
        );

        when(activityLogRepository.sumCo2eGroupedByUserId()).thenReturn(totals);
        when(activityLogRepository.sumCategoryCo2eGroupedByUserId()).thenReturn(Collections.emptyList());
        when(badgeService.getGamificationOverview(eq(currentUser), any(), any())).thenReturn(createMockGamification());

        LeaderboardOverviewResponse response = leaderboardService.getLeaderboardOverview("ALL_TIME", currentUser);

        assertThat(response.period()).isEqualTo("ALL_TIME");
        assertThat(response.myPerformance().carbonFootprint()).isEqualByComparingTo("120.00");
        assertThat(response.topLeaders()).hasSize(1);
        assertThat(response.topLeaders().get(0).userId()).isEqualTo(1L);
        assertThat(response.topLeaders().get(0).displayName()).isEqualTo("Eco Champion User");
        assertThat(response.topLeaders().get(0).isCurrentUser()).isTrue();
    }

    private GamificationOverviewResponse createMockGamification() {
        EcoLevelInfo ecoLevel = new EcoLevelInfo(2, "Eco Enthusiast", 350, 500, 200, 70.0, "Eco Champion", 150, false);
        ImpactSummaryResponse stats = new ImpactSummaryResponse(12, BigDecimal.valueOf(15.5), 3, 10, 5, 8, 350, List.of());
        return new GamificationOverviewResponse(ecoLevel, stats, null, null, List.of(), List.of());
    }
}
