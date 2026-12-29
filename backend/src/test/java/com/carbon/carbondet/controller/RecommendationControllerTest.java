package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.RecommendationSummaryResponse;
import com.carbon.carbondet.service.RecommendationService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RecommendationControllerTest {

    @Test
    void getRecommendationsUsesAuthenticatedUserEmail() {
        RecommendationService recommendationService = mock(RecommendationService.class);
        RecommendationController controller = new RecommendationController(recommendationService);
        Authentication authentication = new UsernamePasswordAuthenticationToken("user@example.com", null);

        RecommendationSummaryResponse mockResponse = new RecommendationSummaryResponse(
                LocalDate.now().minusDays(30),
                LocalDate.now(),
                BigDecimal.ZERO,
                0,
                List.of(),
                List.of(),
                "Summary",
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                true,
                "NO_ACTIVITIES",
                OffsetDateTime.now()
        );

        when(recommendationService.getRecommendations("user@example.com", false)).thenReturn(mockResponse);

        RecommendationSummaryResponse response = controller.getRecommendations(authentication);

        assertThat(response).isSameAs(mockResponse);
        verify(recommendationService).getRecommendations("user@example.com", false);
    }

    @Test
    void regenerateRecommendationsForcesRefreshForAuthenticatedUser() {
        RecommendationService recommendationService = mock(RecommendationService.class);
        RecommendationController controller = new RecommendationController(recommendationService);
        Authentication authentication = new UsernamePasswordAuthenticationToken("user@example.com", null);

        RecommendationSummaryResponse mockResponse = new RecommendationSummaryResponse(
                LocalDate.now().minusDays(30),
                LocalDate.now(),
                new BigDecimal("50.00"),
                5,
                List.of(),
                List.of(),
                "Summary",
                new BigDecimal("10.00"),
                new BigDecimal("20.0"),
                true,
                "SUCCESS",
                OffsetDateTime.now()
        );

        when(recommendationService.getRecommendations("user@example.com", true)).thenReturn(mockResponse);

        RecommendationSummaryResponse response = controller.regenerateRecommendations(authentication);

        assertThat(response).isSameAs(mockResponse);
        verify(recommendationService).getRecommendations("user@example.com", true);
    }

    @Test
    void getOverviewReturnsOverviewResponseWithoutTriggeringGemini() {
        RecommendationService recommendationService = mock(RecommendationService.class);
        RecommendationController controller = new RecommendationController(recommendationService);
        Authentication authentication = new UsernamePasswordAuthenticationToken("user@example.com", null);

        com.carbon.carbondet.dto.RecommendationOverviewResponse mockOverview = new com.carbon.carbondet.dto.RecommendationOverviewResponse(
                new BigDecimal("120.50"),
                "TRANSPORTATION",
                new BigDecimal("60.25"),
                new BigDecimal("50.0"),
                12L,
                new BigDecimal("25.00"),
                new BigDecimal("20.7"),
                OffsetDateTime.now(),
                null,
                true,
                false
        );

        when(recommendationService.getOverviewOnly("user@example.com", "en")).thenReturn(mockOverview);

        com.carbon.carbondet.dto.RecommendationOverviewResponse response = controller.getOverview(authentication, "en");

        assertThat(response).isSameAs(mockOverview);
        verify(recommendationService).getOverviewOnly("user@example.com", "en");
    }

    @Test
    void getUserHistoryReturnsHistoryListForAuthenticatedUser() {
        RecommendationService recommendationService = mock(RecommendationService.class);
        RecommendationController controller = new RecommendationController(recommendationService);
        Authentication authentication = new UsernamePasswordAuthenticationToken("user@example.com", null);

        com.carbon.carbondet.dto.RecommendationHistorySummaryResponse mockHist = new com.carbon.carbondet.dto.RecommendationHistorySummaryResponse(
                1L,
                LocalDate.now().minusDays(30),
                LocalDate.now(),
                new BigDecimal("120.00"),
                5L,
                new BigDecimal("20.00"),
                new BigDecimal("16.6"),
                3,
                "Summary",
                "en",
                OffsetDateTime.now()
        );

        when(recommendationService.getUserHistory("user@example.com")).thenReturn(List.of(mockHist));

        List<com.carbon.carbondet.dto.RecommendationHistorySummaryResponse> history = controller.getHistory(authentication);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).id()).isEqualTo(1L);
        verify(recommendationService).getUserHistory("user@example.com");
    }

    @Test
    void getHistoryDetailReturnsStoredSnapshot() {
        RecommendationService recommendationService = mock(RecommendationService.class);
        RecommendationController controller = new RecommendationController(recommendationService);
        Authentication authentication = new UsernamePasswordAuthenticationToken("user@example.com", null);

        RecommendationSummaryResponse mockDetail = new RecommendationSummaryResponse(
                LocalDate.now().minusDays(30),
                LocalDate.now(),
                new BigDecimal("100.00"),
                4L,
                List.of(),
                List.of(),
                "Stored Summary",
                new BigDecimal("15.00"),
                new BigDecimal("15.0"),
                true,
                "SUCCESS",
                OffsetDateTime.now()
        );

        when(recommendationService.getHistoryDetail("user@example.com", 42L)).thenReturn(mockDetail);

        RecommendationSummaryResponse response = controller.getHistoryDetail(authentication, 42L);

        assertThat(response).isSameAs(mockDetail);
        verify(recommendationService).getHistoryDetail("user@example.com", 42L);
    }
}
