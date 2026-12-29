package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record SupportTicketReplyResponse(
        Long id,
        Long senderId,
        String senderName,
        String senderEmail,
        String senderRole,
        String message,
        OffsetDateTime createdAt
) {}
