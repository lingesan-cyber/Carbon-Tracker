package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.enums.GoalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface GoalRepository extends JpaRepository<Goal, Long> {
    List<Goal> findAllByUserIdOrderByStartDateDesc(Long userId);
    Optional<Goal> findByIdAndUserId(Long id, Long userId);
    List<Goal> findAllByStatus(GoalStatus status);
    List<Goal> findAllByUserIdAndStatus(Long userId, GoalStatus status);

    @Query("SELECT g FROM Goal g JOIN FETCH g.user WHERE g.id = :goalId")
    Optional<Goal> findWithUserById(@Param("goalId") Long goalId);

    @Query("""
            SELECT g FROM Goal g
            JOIN com.carbon.carbondet.entity.OrganizationEmployee oe ON oe.user.id = g.user.id
            JOIN FETCH g.user
            WHERE oe.organization.id = :orgId
            ORDER BY g.startDate DESC
            """)
    List<Goal> findAllByOrganizationId(@Param("orgId") Long orgId);

    @Query("""
            SELECT g FROM Goal g JOIN FETCH g.user
            WHERE g.status = com.carbon.carbondet.enums.GoalStatus.COMPLETED
              AND g.completionEmailStatus = 'FAILED'
              AND g.completionEmailAttempts < 5
              AND (g.completionEmailLastError IS NULL OR g.completionEmailLastError NOT LIKE 'UNCERTAIN:%')
            """)
    List<Goal> findRetryableFailedCompletionEmails();

    @Modifying
    @Query("""
            UPDATE Goal g
               SET g.completionEmailStatus = 'PENDING',
                   g.completionEmailAttempts = g.completionEmailAttempts + 1
             WHERE g.id = :goalId
               AND g.status = com.carbon.carbondet.enums.GoalStatus.COMPLETED
               AND g.completionEmailStatus IN ('NONE', 'FAILED')
               AND (g.completionEmailLastError IS NULL OR g.completionEmailLastError NOT LIKE 'UNCERTAIN:%')
            """)
    int claimCompletionEmailSend(@Param("goalId") Long goalId);

    @Modifying
    @Query("""
            UPDATE Goal g
               SET g.completionEmailStatus = :status,
                   g.completionEmailSentAt = :sentAt,
                   g.completionEmailLastError = :error
             WHERE g.id = :goalId
            """)
    void updateCompletionEmailResult(
            @Param("goalId") Long goalId,
            @Param("status") String status,
            @Param("sentAt") OffsetDateTime sentAt,
            @Param("error") String error
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Goal g WHERE g.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);
}
