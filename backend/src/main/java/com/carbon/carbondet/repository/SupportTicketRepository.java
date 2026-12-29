package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    boolean existsByTicketNumber(String ticketNumber);

    @Query("""
            SELECT t FROM SupportTicket t
            JOIN FETCH t.user u
            LEFT JOIN FETCH t.resolvedBy rb
            WHERE u.id = :userId
              AND (:status IS NULL OR t.status = :status)
              AND (:search = '' OR LOWER(t.ticketNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(t.subject) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(t.description) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY t.updatedAt DESC, t.createdAt DESC
            """)
    List<SupportTicket> findUserTickets(
            @Param("userId") Long userId,
            @Param("status") TicketStatus status,
            @Param("search") String search);

    @Query("""
            SELECT t FROM SupportTicket t
            JOIN FETCH t.user u
            LEFT JOIN FETCH t.resolvedBy rb
            WHERE t.id = :id
            """)
    Optional<SupportTicket> findByIdWithUsers(@Param("id") Long id);

    @Query(value = """
            SELECT t FROM SupportTicket t
            JOIN FETCH t.user u
            LEFT JOIN FETCH t.resolvedBy rb
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:search = '' OR LOWER(t.ticketNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(t.subject) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """,
            countQuery = """
            SELECT COUNT(t) FROM SupportTicket t
            JOIN t.user u
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:search = '' OR LOWER(t.ticketNumber) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(t.subject) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<SupportTicket> searchAdminTickets(
            @Param("status") TicketStatus status,
            @Param("priority") TicketPriority priority,
            @Param("search") String search,
            Pageable pageable);

    long countByStatus(TicketStatus status);

    long countByPriority(TicketPriority priority);

    long countByCreatedAtGreaterThanEqual(OffsetDateTime since);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE SupportTicket t SET t.resolvedBy = null WHERE t.resolvedBy.id IN :userIds")
    void clearResolvedByForUserIds(@Param("userIds") List<Long> userIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SupportTicket t WHERE t.user.id IN :userIds")
    void deleteAllByUserIdIn(@Param("userIds") List<Long> userIds);
}
