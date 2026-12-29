package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.service.GoalProgressService;
import com.carbon.carbondet.service.GoalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class GoalControllerTest {

    private GoalService goalService;
    private GoalProgressService progressService;
    private GoalController controller;
    private Authentication auth;
    private User testUser;

    @BeforeEach
    void setUp() {
        goalService = mock(GoalService.class);
        progressService = mock(GoalProgressService.class);
        controller = new GoalController(goalService, progressService);
        auth = new UsernamePasswordAuthenticationToken("user@example.com", null);

        testUser = new User();
        testUser.setId(10L);
        testUser.setEmail("user@example.com");
        when(goalService.user("user@example.com")).thenReturn(testUser);
    }

    @Test
    void baseline_callsProgressServiceWithUserId() {
        LocalDate startDate = LocalDate.of(2026, 11, 1);
        GoalBaselineResponse mockBaseline = new GoalBaselineResponse(
                startDate.minusDays(30), startDate.minusDays(1),
                new BigDecimal("120.00"), 5, new BigDecimal("4.00")
        );
        when(progressService.calculateBaseline(10L, startDate)).thenReturn(mockBaseline);

        GoalBaselineResponse res = controller.baseline(auth, startDate);

        assertThat(res).isSameAs(mockBaseline);
        verify(progressService).calculateBaseline(10L, startDate);
    }

    @Test
    void summary_callsProgressServiceWithUserId() {
        GoalSummaryStatsResponse mockSummary = new GoalSummaryStatsResponse(
                3, 2, new BigDecimal("18.5"), 1
        );
        when(progressService.getSummaryStats(10L)).thenReturn(mockSummary);

        GoalSummaryStatsResponse res = controller.summary(auth);

        assertThat(res).isSameAs(mockSummary);
        verify(progressService).getSummaryStats(10L);
    }

    @Test
    void weeklyProgress_callsProgressServiceWithGoalId() {
        WeeklyGoalProgressResponse week1 = new WeeklyGoalProgressResponse(
                1L, 100L, 1, LocalDate.now().minusDays(7), LocalDate.now().minusDays(1),
                new BigDecimal("25.0"), new BigDecimal("30.0"), new BigDecimal("30.0"),
                new BigDecimal("16.7"), "ON_TRACK"
        );
        when(progressService.getWeeklyProgress(100L)).thenReturn(List.of(week1));

        List<WeeklyGoalProgressResponse> res = controller.weeklyProgress(auth, 100L);

        assertThat(res).hasSize(1);
        assertThat(res.get(0)).isSameAs(week1);
        verify(progressService).getWeeklyProgress(100L);
    }

    @Test
    void pauseAndResume_delegateToGoalService() {
        controller.pause(auth, 100L);
        verify(goalService).pause("user@example.com", 100L);

        controller.resume(auth, 100L);
        verify(goalService).resume("user@example.com", 100L);
    }

    @Test
    void notifications_delegatesToProgressServiceWithAuthenticatedUserId() {
        GoalNotificationResponse notif = new GoalNotificationResponse(
                1L, 100L, "Transportation Goal", "INFO", "Approaching deadline", "key_1", false, null
        );
        when(progressService.getNotifications(10L)).thenReturn(List.of(notif));

        List<GoalNotificationResponse> res = controller.notifications(auth);

        assertThat(res).hasSize(1);
        assertThat(res.get(0).goalTitle()).isEqualTo("Transportation Goal");
        assertThat(res.get(0).goalId()).isEqualTo(100L);
        verify(progressService).getNotifications(10L);
    }

    @Test
    void markNotificationRead_callsProgressServiceWithUserAndNotificationId() {
        controller.markNotificationRead(auth, 50L);
        verify(progressService).markNotificationRead(10L, 50L);
    }

    @Test
    void markAllNotificationsRead_callsProgressServiceWithUserId() {
        controller.markAllNotificationsRead(auth);
        verify(progressService).markAllNotificationsRead(10L);
    }
}
