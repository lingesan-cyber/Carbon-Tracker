package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.DailyRoutine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyRoutineRepository extends JpaRepository<DailyRoutine, Long> {

    List<DailyRoutine> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<DailyRoutine> findByIdAndUserId(Long id, Long userId);

    long countByUserIdAndStatus(Long userId, String status);

    @Query("""
        SELECT r FROM DailyRoutine r
        JOIN FETCH r.user u
        WHERE r.status = 'ACTIVE'
          AND u.active = true
          AND (r.endDate IS NULL OR r.endDate >= :today)
          AND r.startDate <= :today
    """)
    List<DailyRoutine> findActiveRoutinesForDate(@Param("today") LocalDate today);

    @Query("""
        SELECT r FROM DailyRoutine r
        WHERE r.status = 'ACTIVE'
          AND r.endDate IS NOT NULL
          AND r.endDate < :today
    """)
    List<DailyRoutine> findActiveRoutinesPastEndDate(@Param("today") LocalDate today);
}
