package com.carbon.carbondet.dto;

import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;

import java.time.OffsetDateTime;

public record SupportTicketResponse(
        Long id,
        String ticketNumber,
        Long userId,
        String userName,
        String userEmail,
        String subject,
        TicketCategory category,
        String categoryDisplayName,
        TicketPriority priority,
        String descriptionPreview,
        TicketStatus status,
        boolean hasAttachment,
        String attachmentName,
        String adminResponse,
        String resolutionMessage,
        String resolvedByName,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime resolvedAt
) {}
