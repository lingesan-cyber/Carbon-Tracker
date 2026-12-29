package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.RecommendationHistorySummaryResponse;
import com.carbon.carbondet.dto.RecommendationOverviewResponse;
import com.carbon.carbondet.dto.RecommendationSummaryResponse;
import com.carbon.carbondet.service.RecommendationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping({"/api/recommendations", "/api/user/recommendations"})
@PreAuthorize("isAuthenticated()")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping
    public RecommendationSummaryResponse getRecommendations(
            Authentication auth,
            @RequestParam(value = "lang", required = false) String lang) {
        if (lang != null && !lang.isBlank()) {
            return recommendationService.getRecommendations(auth.getName(), false, lang);
        }
        return recommendationService.getRecommendations(auth.getName(), false);
    }

    @GetMapping("/overview")
    public RecommendationOverviewResponse getOverview(
            Authentication auth,
            @RequestParam(value = "lang", required = false) String lang) {
        return recommendationService.getOverviewOnly(auth.getName(), lang);
    }

    @PostMapping("/generate")
    public RecommendationSummaryResponse regenerateRecommendations(
            Authentication auth,
            @RequestParam(value = "lang", required = false) String lang) {
        if (lang != null && !lang.isBlank()) {
            return recommendationService.getRecommendations(auth.getName(), true, lang);
        }
        return recommendationService.getRecommendations(auth.getName(), true);
    }

    @GetMapping("/history")
    public List<RecommendationHistorySummaryResponse> getHistory(Authentication auth) {
        return recommendationService.getUserHistory(auth.getName());
    }

    @GetMapping("/history/{id}")
    public RecommendationSummaryResponse getHistoryDetail(
            Authentication auth,
            @PathVariable("id") Long id) {
        return recommendationService.getHistoryDetail(auth.getName(), id);
    }

    // Overloads for programmatic and unit test calls without query parameter
    public RecommendationSummaryResponse getRecommendations(Authentication auth) {
        return getRecommendations(auth, null);
    }

    public RecommendationSummaryResponse regenerateRecommendations(Authentication auth) {
        return regenerateRecommendations(auth, null);
    }
}
