package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.service.BadgeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BadgeControllerTest {

    @Mock
    private BadgeService badgeService;

    @Mock
    private Authentication authentication;

    private BadgeController controller;
    private User testUser;

    @BeforeEach
    void setUp() {
        controller = new BadgeController(badgeService);
        testUser = new User();
        testUser.setId(1L);
        testUser.setEmail("tester@example.com");
    }

    @Test
    void all_returnsAvailableBadges() {
        BadgeResponse b1 = new BadgeResponse(1L, "First Step", "Description", "Footprints", "TOTAL_ACTIVITIES", BigDecimal.ONE, null);
        when(badgeService.available()).thenReturn(List.of(b1));

        List<BadgeResponse> result = controller.all();
        assertThat(result).hasSize(1);
        assertThat(result.get(0).name()).isEqualTo("First Step");
    }

    @Test
    void earned_returnsEarnedBadges() {
        BadgeResponse b1 = new BadgeResponse(1L, "First Step", "Description", "Footprints", "TOTAL_ACTIVITIES", BigDecimal.ONE, null);
        when(badgeService.user(authentication)).thenReturn(testUser);
        when(badgeService.earned(testUser)).thenReturn(List.of(b1));

        List<BadgeResponse> result = controller.earned(authentication);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).name()).isEqualTo("First Step");
    }

    @Test
    void overview_returnsGamificationOverview() {
        EcoLevelInfo ecoLevel = new EcoLevelInfo(1, "Eco Beginner", 100, 300, 0, 33.3, "Eco Explorer", 200, false);
        ImpactSummaryResponse stats = new ImpactSummaryResponse(10, BigDecimal.ZERO, 2, 10, 3, 5, 250, List.of());
        StreakCalendarResponse calendar = new StreakCalendarResponse(2026, 11, 3, 5, 3, 30, 10.0, List.of(), java.util.Map.of());
        GamificationOverviewResponse mockOverview = new GamificationOverviewResponse(
                ecoLevel, stats, null, calendar, List.of(), List.of()
        );

        when(badgeService.user(authentication)).thenReturn(testUser);
        when(badgeService.getGamificationOverview(testUser, 2026, 11)).thenReturn(mockOverview);

        GamificationOverviewResponse response = controller.overview(authentication, 2026, 11);
        assertThat(response).isNotNull();
        assertThat(response.ecoLevel().levelName()).isEqualTo("Eco Beginner");
        assertThat(response.stats().currentStreak()).isEqualTo(3);
    }
}
