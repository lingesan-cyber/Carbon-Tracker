package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.EmissionFactorRequest;
import com.carbon.carbondet.dto.EmissionFactorResponse;
import com.carbon.carbondet.service.EmissionFactorService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/emission-factors")
public class EmissionFactorController {
    private final EmissionFactorService service;

    public EmissionFactorController(EmissionFactorService service) {
        this.service = service;
    }

    @GetMapping
    public List<EmissionFactorResponse> all(@RequestParam(required = false, defaultValue = "false") boolean includeInactive) {
        return service.all(includeInactive);
    }

    @GetMapping("/category/{category}")
    public List<EmissionFactorResponse> category(@PathVariable String category) {
        return service.byCategory(category);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public EmissionFactorResponse create(@Valid @RequestBody EmissionFactorRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public EmissionFactorResponse update(@PathVariable Long id, @Valid @RequestBody EmissionFactorRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
