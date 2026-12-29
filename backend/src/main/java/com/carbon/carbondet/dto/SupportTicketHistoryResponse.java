package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;

public record SupportTicketHistoryResponse(
        Long id,
        String oldStatus,
        String newStatus,
        String changedByName,
        String changedByRole,
        String note,
        OffsetDateTime createdAt
) {}
