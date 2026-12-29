package com.carbon.carbondet.repository;

import com.carbon.carbondet.dto.GoalNotificationResponse;
import com.carbon.carbondet.entity.GoalNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface GoalNotificationRepository extends JpaRepository<GoalNotification, Long> {

    @Query("""
        SELECT new com.carbon.carbondet.dto.GoalNotificationResponse(
            n.id,
            g.id,
            CASE WHEN n.notificationType LIKE 'SUPPORT_%' THEN 'Customer Support' ELSE COALESCE(n.title, COALESCE(g.title, 'Carbon Goal')) END,
            n.notificationType,
            n.message,
            n.eventKey,
            n.isRead,
            n.createdAt
        )
        FROM GoalNotification n
        LEFT JOIN n.goal g
        WHERE n.user.id = :userId
        ORDER BY n.createdAt DESC
    """)
    List<GoalNotificationResponse> findNotificationResponsesByUserId(@Param("userId") Long userId);

    @Query("""
        SELECT new com.carbon.carbondet.dto.GoalNotificationResponse(
            n.id,
            g.id,
            CASE WHEN n.notificationType LIKE 'SUPPORT_%' THEN 'Customer Support' ELSE COALESCE(n.title, COALESCE(g.title, 'Carbon Goal')) END,
            n.notificationType,
            n.message,
            n.eventKey,
            n.isRead,
            n.createdAt
        )
        FROM GoalNotification n
        LEFT JOIN n.goal g
        WHERE n.user.id = :userId AND n.isRead = false
        ORDER BY n.createdAt DESC
    """)
    List<GoalNotificationResponse> findUnreadNotificationResponsesByUserId(@Param("userId") Long userId);

    @Query("SELECT n FROM GoalNotification n LEFT JOIN FETCH n.goal WHERE n.user.id = :userId ORDER BY n.createdAt DESC")
    List<GoalNotification> findAllByUserIdOrderByCreatedAtDesc(@Param("userId") Long userId);

    @Query("SELECT n FROM GoalNotification n LEFT JOIN FETCH n.goal WHERE n.user.id = :userId AND n.isRead = false ORDER BY n.createdAt DESC")
    List<GoalNotification> findAllByUserIdAndIsReadFalseOrderByCreatedAtDesc(@Param("userId") Long userId);

    long countByUserIdAndIsReadFalse(Long userId);

    boolean existsByUserIdAndEventKey(Long userId, String eventKey);

    boolean existsByOrganizationIdAndEventKey(Long organizationId, String eventKey);

    @Modifying
    @Query("update GoalNotification n set n.isRead = true where n.id = :notificationId and n.user.id = :userId")
    int markAsReadByIdAndUserId(@Param("userId") Long userId, @Param("notificationId") Long notificationId);

    @Modifying
    @Query("update GoalNotification n set n.isRead = true where n.user.id = :userId")
    void markAllAsReadByUserId(@Param("userId") Long userId);

    @Query(value = """
        SELECT n FROM GoalNotification n
        LEFT JOIN FETCH n.goal
        WHERE n.user.id = :userId
          AND n.recipientRole = :recipientRole
          AND (:unreadOnly = false OR n.isRead = false)
        ORDER BY n.createdAt DESC, n.id DESC
    """, countQuery = """
        SELECT COUNT(n) FROM GoalNotification n
        WHERE n.user.id = :userId
          AND n.recipientRole = :recipientRole
          AND (:unreadOnly = false OR n.isRead = false)
    """)
    Page<GoalNotification> findPageByUserIdAndRecipientRole(
            @Param("userId") Long userId,
            @Param("recipientRole") String recipientRole,
            @Param("unreadOnly") boolean unreadOnly,
            Pageable pageable);

    @Query(value = """
        SELECT n FROM GoalNotification n
        LEFT JOIN FETCH n.goal
        WHERE n.organization.id = :organizationId
          AND n.recipientRole = 'ORGANIZATION'
          AND (:unreadOnly = false OR n.isRead = false)
        ORDER BY n.createdAt DESC, n.id DESC
    """, countQuery = """
        SELECT COUNT(n) FROM GoalNotification n
        WHERE n.organization.id = :organizationId
          AND n.recipientRole = 'ORGANIZATION'
          AND (:unreadOnly = false OR n.isRead = false)
    """)
    Page<GoalNotification> findPageByOrganizationId(
            @Param("organizationId") Long organizationId,
            @Param("unreadOnly") boolean unreadOnly,
            Pageable pageable);

    long countByUserIdAndRecipientRoleAndIsReadFalse(Long userId, String recipientRole);

    long countByOrganizationIdAndRecipientRoleAndIsReadFalse(Long organizationId, String recipientRole);

    @Modifying
    @Query("""
        UPDATE GoalNotification n
           SET n.isRead = true,
               n.readAt = COALESCE(n.readAt, :readAt)
         WHERE n.id = :notificationId
           AND n.user.id = :userId
           AND n.recipientRole = :recipientRole
    """)
    int markAsReadForUserAndRole(
            @Param("notificationId") Long notificationId,
            @Param("userId") Long userId,
            @Param("recipientRole") String recipientRole,
            @Param("readAt") OffsetDateTime readAt);

    @Modifying
    @Query("""
        UPDATE GoalNotification n
           SET n.isRead = true,
               n.readAt = COALESCE(n.readAt, :readAt)
         WHERE n.user.id = :userId
           AND n.recipientRole = :recipientRole
           AND n.isRead = false
    """)
    int markAllAsReadForUserAndRole(
            @Param("userId") Long userId,
            @Param("recipientRole") String recipientRole,
            @Param("readAt") OffsetDateTime readAt);

    @Modifying
    @Query("""
        UPDATE GoalNotification n
           SET n.isRead = true,
               n.readAt = COALESCE(n.readAt, :readAt)
         WHERE n.id = :notificationId
           AND n.organization.id = :organizationId
           AND n.recipientRole = 'ORGANIZATION'
    """)
    int markAsReadForOrganization(
            @Param("notificationId") Long notificationId,
            @Param("organizationId") Long organizationId,
            @Param("readAt") OffsetDateTime readAt);

    @Modifying
    @Query("""
        UPDATE GoalNotification n
           SET n.isRead = true,
               n.readAt = COALESCE(n.readAt, :readAt)
         WHERE n.organization.id = :organizationId
           AND n.recipientRole = 'ORGANIZATION'
           AND n.isRead = false
    """)
    int markAllAsReadForOrganization(
            @Param("organizationId") Long organizationId,
            @Param("readAt") OffsetDateTime readAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GoalNotification n WHERE n.goal.id IN (SELECT g.id FROM Goal g WHERE g.user.id IN :userIds)")
    void deleteAllByGoalUserIdIn(@Param("userIds") List<Long> userIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GoalNotification n WHERE n.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GoalNotification n WHERE n.organization.id = :orgId")
    void deleteAllByOrganizationId(@Param("orgId") Long orgId);

    /**
     * Bulk-deletes expired in-app notifications strictly older than the given cutoff timestamp
     * across all recipient roles (USER, ADMIN, ORGANIZATION) and read statuses without loading entities.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM GoalNotification n WHERE n.createdAt < :cutoff")
    int deleteByCreatedAtBefore(@Param("cutoff") OffsetDateTime cutoff);
}
