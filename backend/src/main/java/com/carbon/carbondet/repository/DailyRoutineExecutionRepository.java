package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.DailyRoutineExecution;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyRoutineExecutionRepository extends JpaRepository<DailyRoutineExecution, Long> {

    Optional<DailyRoutineExecution> findByRoutineIdAndScheduledDate(Long routineId, LocalDate scheduledDate);

    boolean existsByRoutineIdAndScheduledDate(Long routineId, LocalDate scheduledDate);

    long countByUserIdAndStatusAndScheduledDateBetween(
            Long userId, String status, LocalDate startDate, LocalDate endDate);

    List<DailyRoutineExecution> findAllByUserIdAndScheduledDate(Long userId, LocalDate scheduledDate);

    @Query(value = """
        SELECT e FROM DailyRoutineExecution e
        JOIN FETCH e.routine r
        LEFT JOIN FETCH e.activityLog a
        WHERE e.user.id = :userId
          AND (:status IS NULL OR e.status = :status)
          AND (:routineId IS NULL OR r.id = :routineId)
        ORDER BY e.scheduledDate DESC, e.id DESC
    """, countQuery = """
        SELECT COUNT(e) FROM DailyRoutineExecution e
        WHERE e.user.id = :userId
          AND (:status IS NULL OR e.status = :status)
          AND (:routineId IS NULL OR e.routine.id = :routineId)
    """)
    Page<DailyRoutineExecution> findHistory(
            @Param("userId") Long userId,
            @Param("status") String status,
            @Param("routineId") Long routineId,
            Pageable pageable);
}
