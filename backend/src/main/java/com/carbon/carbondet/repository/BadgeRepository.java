package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.Badge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BadgeRepository extends JpaRepository<Badge, Long> {
    List<Badge> findAllByIsActiveTrueOrderByCriteriaValueAsc();

    java.util.Optional<Badge> findByName(String name);

    List<Badge> findByCriteriaTypeAndIsActiveTrueOrderByCriteriaValueAsc(String criteriaType);
}