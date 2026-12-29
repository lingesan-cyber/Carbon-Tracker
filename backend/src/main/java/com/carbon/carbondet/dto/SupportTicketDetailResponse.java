package com.carbon.carbondet.dto;

import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;

import java.time.OffsetDateTime;
import java.util.List;

public record SupportTicketDetailResponse(
        Long id,
        String ticketNumber,
        Long userId,
        String userName,
        String userEmail,
        String subject,
        TicketCategory category,
        String categoryDisplayName,
        TicketPriority priority,
        String description,
        TicketStatus status,
        boolean hasAttachment,
        String attachmentName,
        String attachmentContentType,
        Long attachmentSize,
        String adminResponse,
        String resolutionMessage,
        Long resolvedById,
        String resolvedByName,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime resolvedAt,
        List<SupportTicketReplyResponse> replies,
        List<SupportTicketHistoryResponse> history
) {}
