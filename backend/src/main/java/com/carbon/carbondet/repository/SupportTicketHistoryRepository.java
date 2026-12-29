package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.SupportTicketHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SupportTicketHistoryRepository extends JpaRepository<SupportTicketHistory, Long> {

    @Query("""
            SELECT h FROM SupportTicketHistory h
            LEFT JOIN FETCH h.changedBy cb
            WHERE h.ticket.id = :ticketId
            ORDER BY h.createdAt ASC
            """)
    List<SupportTicketHistory> findByTicketIdWithUserOrderByCreatedAtAsc(@Param("ticketId") Long ticketId);

    @Query("""
            SELECT h FROM SupportTicketHistory h
            JOIN FETCH h.ticket
            WHERE h.changedBy.id = :adminId
            ORDER BY h.createdAt DESC, h.id DESC
            """)
    List<SupportTicketHistory> findRecentByChangedById(@Param("adminId") Long adminId, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SupportTicketHistory h WHERE h.ticket.id IN (SELECT t.id FROM SupportTicket t WHERE t.user.id IN :userIds)")
    void deleteAllByTicketUserIdIn(@Param("userIds") List<Long> userIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE SupportTicketHistory h SET h.changedBy = null WHERE h.changedBy.id IN :userIds")
    void clearChangedByForUserIds(@Param("userIds") List<Long> userIds);
}
