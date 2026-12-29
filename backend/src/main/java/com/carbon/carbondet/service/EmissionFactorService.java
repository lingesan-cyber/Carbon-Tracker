package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.EmissionFactorRequest;
import com.carbon.carbondet.dto.EmissionFactorResponse;
import com.carbon.carbondet.entity.EmissionFactor;
import com.carbon.carbondet.repository.EmissionFactorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class EmissionFactorService {
    private final EmissionFactorRepository repository;
    private NotificationService notificationService;

    public EmissionFactorService(EmissionFactorRepository repository) {
        this.repository = repository;
    }

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<EmissionFactorResponse> all() {
        return all(false);
    }

    @Transactional(readOnly = true)
    public List<EmissionFactorResponse> all(boolean includeInactive) {
        if (includeInactive) {
            return repository.findAllByOrderByCategoryAscActivityTypeAsc().stream()
                    .map(EmissionFactorResponse::from)
                    .toList();
        }
        return repository.findAllByIsActiveTrueOrderByCategoryAscActivityTypeAsc().stream()
                .map(EmissionFactorResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmissionFactorResponse> byCategory(String category) {
        return repository.findAllByCategoryIgnoreCaseAndIsActiveTrueOrderByActivityTypeAsc(category).stream()
                .map(EmissionFactorResponse::from)
                .toList();
    }

    @Transactional
    public EmissionFactorResponse create(EmissionFactorRequest request) {
        String category = request.category().trim().toUpperCase();
        String activityType = request.activityType().trim().toLowerCase();
        String unit = request.unit().trim();

        if (repository.existsByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCase(category, activityType, unit)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An emission factor for category '" + category + "', activity '" + activityType + "', and unit '" + unit + "' already exists.");
        }

        EmissionFactor factor = new EmissionFactor();
        factor.setCategory(category);
        factor.setActivityType(activityType);
        factor.setUnit(unit);
        factor.setKgCo2ePerUnit(request.kgCo2ePerUnit());
        factor.setIsActive(request.isActive() == null || request.isActive());

        EmissionFactor saved = repository.save(factor);
        if (notificationService != null) {
            notificationService.notifyAdmins(
                    "SYSTEM",
                    "ADMIN_EMISSION_FACTOR",
                    "Emission Factor Added",
                    "Added factor for " + saved.getCategory() + " / " + saved.getActivityType() + ".",
                    "notificationsModule.events.adminFactorUpdated",
                    java.util.Map.of("category", saved.getCategory(), "activityType", saved.getActivityType()),
                    "EMISSION_FACTOR",
                    saved.getId(),
                    "/admin/emission-factors",
                    "admin_ef_create_" + saved.getId()
            );
        }
        return EmissionFactorResponse.from(saved);
    }

    @Transactional
    public EmissionFactorResponse update(Long id, EmissionFactorRequest request) {
        EmissionFactor factor = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Emission factor not found"));

        String category = request.category().trim().toUpperCase();
        String activityType = request.activityType().trim().toLowerCase();
        String unit = request.unit().trim();

        if (repository.existsByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIdNot(category, activityType, unit, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Another emission factor for category '" + category + "', activity '" + activityType + "', and unit '" + unit + "' already exists.");
        }

        factor.setCategory(category);
        factor.setActivityType(activityType);
        factor.setUnit(unit);
        factor.setKgCo2ePerUnit(request.kgCo2ePerUnit());
        factor.setIsActive(request.isActive() == null || request.isActive());

        EmissionFactor saved = repository.save(factor);
        if (notificationService != null) {
            notificationService.notifyAdmins(
                    "SYSTEM",
                    "ADMIN_EMISSION_FACTOR",
                    "Emission Factor Updated",
                    "Updated factor for " + saved.getCategory() + " / " + saved.getActivityType() + ".",
                    "notificationsModule.events.adminFactorUpdated",
                    java.util.Map.of("category", saved.getCategory(), "activityType", saved.getActivityType()),
                    "EMISSION_FACTOR",
                    saved.getId(),
                    "/admin/emission-factors",
                    "admin_ef_update_" + saved.getId() + "_" + System.currentTimeMillis()
            );
        }
        return EmissionFactorResponse.from(saved);
    }

    @Transactional
    public void delete(Long id) {
        EmissionFactor factor = repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Emission factor not found"));
        factor.setIsActive(false);
        repository.save(factor);
    }
}
