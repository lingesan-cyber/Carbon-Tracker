package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.service.DailyRoutineService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/routines")
public class DailyRoutineController {

    private final DailyRoutineService routineService;

    public DailyRoutineController(DailyRoutineService routineService) {
        this.routineService = routineService;
    }

    @GetMapping("/overview")
    public DailyRoutineOverviewResponse overview(Authentication auth) {
        return routineService.getOverview(auth.getName());
    }

    @GetMapping
    public List<DailyRoutineResponse> list(Authentication auth) {
        return routineService.listRoutines(auth.getName());
    }

    @GetMapping("/{id}")
    public DailyRoutineResponse getOne(Authentication auth, @PathVariable Long id) {
        return routineService.getRoutine(auth.getName(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DailyRoutineResponse create(Authentication auth, @Valid @RequestBody DailyRoutineRequest request) {
        return routineService.createRoutine(auth.getName(), request);
    }

    @PutMapping("/{id}")
    public DailyRoutineResponse update(Authentication auth,
                                       @PathVariable Long id,
                                       @Valid @RequestBody DailyRoutineRequest request) {
        return routineService.updateRoutine(auth.getName(), id, request);
    }

    @PostMapping("/{id}/pause")
    public DailyRoutineResponse pause(Authentication auth, @PathVariable Long id) {
        return routineService.pauseRoutine(auth.getName(), id);
    }

    @PostMapping("/{id}/resume")
    public DailyRoutineResponse resume(Authentication auth, @PathVariable Long id) {
        return routineService.resumeRoutine(auth.getName(), id);
    }

    @PostMapping("/{id}/skip-today")
    public DailyRoutineExecutionResponse skipToday(Authentication auth, @PathVariable Long id) {
        return routineService.skipToday(auth.getName(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication auth, @PathVariable Long id) {
        routineService.deleteRoutine(auth.getName(), id);
    }

    @GetMapping("/history")
    public DailyRoutineHistoryPageResponse history(
            Authentication auth,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long routineId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return routineService.getHistory(auth.getName(), status, routineId, page, size);
    }
}
