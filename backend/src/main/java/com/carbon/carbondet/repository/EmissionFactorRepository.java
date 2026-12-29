package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.EmissionFactor;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmissionFactorRepository extends JpaRepository<EmissionFactor, Long> {
    List<EmissionFactor> findAllByIsActiveTrueOrderByCategoryAscActivityTypeAsc();
    List<EmissionFactor> findAllByOrderByCategoryAscActivityTypeAsc();
    List<EmissionFactor> findAllByCategoryIgnoreCaseAndIsActiveTrueOrderByActivityTypeAsc(String category);
    Optional<EmissionFactor> findByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIsActiveTrue(
            String category, String activityType, String unit);
    boolean existsByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCase(
            String category, String activityType, String unit);
    boolean existsByCategoryIgnoreCaseAndActivityTypeIgnoreCaseAndUnitIgnoreCaseAndIdNot(
            String category, String activityType, String unit, Long id);
}
