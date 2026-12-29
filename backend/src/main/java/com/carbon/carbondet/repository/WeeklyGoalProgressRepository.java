package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.WeeklyGoalProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WeeklyGoalProgressRepository extends JpaRepository<WeeklyGoalProgress, Long> {
    List<WeeklyGoalProgress> findAllByGoalIdOrderByWeekNumberAsc(Long goalId);
    Optional<WeeklyGoalProgress> findByGoalIdAndWeekNumber(Long goalId, Integer weekNumber);
    void deleteAllByGoalId(Long goalId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM WeeklyGoalProgress w WHERE w.goal.id IN (SELECT g.id FROM Goal g WHERE g.user.id IN :userIds)")
    void deleteAllByGoalUserIdIn(@Param("userIds") List<Long> userIds);
}
