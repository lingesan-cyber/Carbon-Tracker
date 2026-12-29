package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.BadgeResponse;
import com.carbon.carbondet.dto.GamificationOverviewResponse;
import com.carbon.carbondet.service.BadgeService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/badges")
public class BadgeController {

    private final BadgeService service;

    public BadgeController(BadgeService service) {
        this.service = service;
    }

    @GetMapping
    public List<BadgeResponse> all() {
        return service.available();
    }

    @GetMapping("/earned")
    public List<BadgeResponse> earned(Authentication auth) {
        return service.earned(service.user(auth));
    }

    @GetMapping("/overview")
    public GamificationOverviewResponse overview(
            Authentication auth,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month
    ) {
        return service.getGamificationOverview(service.user(auth), year, month);
    }
}
