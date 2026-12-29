package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.service.GoalProgressService;
import com.carbon.carbondet.service.GoalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/goals")
public class GoalController {
    private final GoalService service;
    private final GoalProgressService progressService;

    public GoalController(GoalService service, GoalProgressService progressService) {
        this.service = service;
        this.progressService = progressService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GoalResponse create(Authentication auth, @Valid @RequestBody GoalRequest request) {
        return service.create(auth.getName(), request);
    }

    @GetMapping
    public List<GoalResponse> all(Authentication auth) {
        return service.findAll(auth.getName());
    }

    @GetMapping("/baseline")
    public GoalBaselineResponse baseline(
            Authentication auth,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) String category) {
        Long userId = service.user(auth.getName()).getId();
        if (category != null && !category.isBlank()) {
            return progressService.calculateBaseline(userId, startDate, category);
        }
        return progressService.calculateBaseline(userId, startDate);
    }

    public GoalBaselineResponse baseline(Authentication auth, LocalDate startDate) {
        return baseline(auth, startDate, null);
    }

    @GetMapping("/summary")
    public GoalSummaryStatsResponse summary(Authentication auth) {
        Long userId = service.user(auth.getName()).getId();
        return progressService.getSummaryStats(userId);
    }

    @GetMapping("/{id}/weekly-progress")
    public List<WeeklyGoalProgressResponse> weeklyProgress(Authentication auth, @PathVariable Long id) {
        return progressService.getWeeklyProgress(id);
    }

    @PutMapping("/{id}")
    public GoalResponse update(
            Authentication auth,
            @PathVariable Long id,
            @Valid @RequestBody GoalRequest request) {
        return service.update(auth.getName(), id, request);
    }

    @PatchMapping("/{id}/status")
    public GoalResponse status(
            Authentication auth,
            @PathVariable Long id,
            @RequestParam GoalStatus status) {
        return service.updateStatus(auth.getName(), id, status);
    }

    @PatchMapping("/{id}/pause")
    public GoalResponse pause(Authentication auth, @PathVariable Long id) {
        return service.pause(auth.getName(), id);
    }

    @PatchMapping("/{id}/resume")
    public GoalResponse resume(Authentication auth, @PathVariable Long id) {
        return service.resume(auth.getName(), id);
    }

    @PatchMapping("/{id}/celebration-seen")
    public GoalResponse markCelebrationSeen(Authentication auth, @PathVariable Long id) {
        return service.markCelebrationSeen(auth.getName(), id);
    }

    @PostMapping("/recalculate")
    public List<GoalResponse> recalculate(Authentication auth) {
        Long userId = service.user(auth.getName()).getId();
        progressService.recalculateAllForUser(userId);
        return service.findAll(auth.getName());
    }

    @GetMapping("/notifications")
    public List<GoalNotificationResponse> notifications(Authentication auth) {
        Long userId = service.user(auth.getName()).getId();
        return progressService.getNotifications(userId);
    }

    @PatchMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markNotificationRead(Authentication auth, @PathVariable Long id) {
        Long userId = service.user(auth.getName()).getId();
        progressService.markNotificationRead(userId, id);
    }

    @PatchMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllNotificationsRead(Authentication auth) {
        Long userId = service.user(auth.getName()).getId();
        progressService.markAllNotificationsRead(userId);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication auth, @PathVariable Long id) {
        service.delete(auth.getName(), id);
    }
}
