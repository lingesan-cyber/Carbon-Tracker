package com.carbon.carbondet.repository;

import com.carbon.carbondet.entity.SupportTicketReply;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SupportTicketReplyRepository extends JpaRepository<SupportTicketReply, Long> {

    @Query("""
            SELECT r FROM SupportTicketReply r
            JOIN FETCH r.sender s
            WHERE r.ticket.id = :ticketId
            ORDER BY r.createdAt ASC
            """)
    List<SupportTicketReply> findByTicketIdWithSenderOrderByCreatedAtAsc(@Param("ticketId") Long ticketId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SupportTicketReply r WHERE r.ticket.id IN (SELECT t.id FROM SupportTicket t WHERE t.user.id IN :userIds) OR r.sender.id IN :userIds")
    void deleteAllByTicketUserIdOrSenderIdIn(@Param("userIds") List<Long> userIds);
}
