package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.service.BadgeService;
import com.carbon.carbondet.service.LeaderboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/leaderboard")
public class LeaderboardController {

    private final LeaderboardService leaderboardService;
    private final BadgeService badgeService;

    public LeaderboardController(LeaderboardService leaderboardService, BadgeService badgeService) {
        this.leaderboardService = leaderboardService;
        this.badgeService = badgeService;
    }

    @GetMapping("/overview")
    public ResponseEntity<LeaderboardOverviewResponse> getOverview(
            @RequestParam(defaultValue = "THIS_MONTH") String period,
            Authentication authentication
    ) {
        User user = badgeService.user(authentication);
        LeaderboardOverviewResponse response = leaderboardService.getLeaderboardOverview(period, user);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/rankings")
    public ResponseEntity<List<LeaderboardUserRankResponse>> getRankings(
            @RequestParam(defaultValue = "THIS_MONTH") String period,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication
    ) {
        User user = badgeService.user(authentication);
        List<LeaderboardUserRankResponse> rankings = leaderboardService.getRankings(period, user, page, size);
        return ResponseEntity.ok(rankings);
    }

    @GetMapping("/benchmarks")
    public ResponseEntity<LeaderboardBenchmarkResponse> getBenchmarks(
            @RequestParam(defaultValue = "THIS_MONTH") String period,
            Authentication authentication
    ) {
        User user = badgeService.user(authentication);
        LeaderboardBenchmarkResponse benchmarks = leaderboardService.getBenchmarks(period, user);
        return ResponseEntity.ok(benchmarks);
    }

    @GetMapping("/category-benchmarks")
    public ResponseEntity<List<CategoryBenchmarkResponse>> getCategoryBenchmarks(
            @RequestParam(defaultValue = "THIS_MONTH") String period,
            Authentication authentication
    ) {
        User user = badgeService.user(authentication);
        List<CategoryBenchmarkResponse> categoryBenchmarks = leaderboardService.getCategoryBenchmarks(period, user);
        return ResponseEntity.ok(categoryBenchmarks);
    }

    @GetMapping("/my-performance")
    public ResponseEntity<LeaderboardMyPerformanceResponse> getMyPerformance(
            @RequestParam(defaultValue = "THIS_MONTH") String period,
            Authentication authentication
    ) {
        User user = badgeService.user(authentication);
        LeaderboardMyPerformanceResponse performance = leaderboardService.getMyPerformance(period, user);
        return ResponseEntity.ok(performance);
    }
}
