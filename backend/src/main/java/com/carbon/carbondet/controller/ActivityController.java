package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.ActivityRequest;
import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.service.ActivityService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/activities")
public class ActivityController {
    private final ActivityService service;
    public ActivityController(ActivityService service) { this.service = service; }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ActivityResponse create(Authentication auth, @Valid @RequestBody ActivityRequest request) {
        return service.create(auth.getName(), request);
    }
    @GetMapping public List<ActivityResponse> all(Authentication auth, @RequestParam(required = false) LocalDate from,
                                                   @RequestParam(required = false) LocalDate to,
                                                   @RequestParam(required = false) String category) {
        return service.findAll(auth.getName(), from, to, category);
    }
    @GetMapping("/{id}") public ActivityResponse one(Authentication auth, @PathVariable Long id) {
        return service.findOne(auth.getName(), id);
    }
    @PutMapping("/{id}") public ActivityResponse update(Authentication auth, @PathVariable Long id,
                                                        @Valid @RequestBody ActivityRequest request) {
        return service.update(auth.getName(), id, request);
    }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(Authentication auth, @PathVariable Long id) { service.delete(auth.getName(), id); }
}
