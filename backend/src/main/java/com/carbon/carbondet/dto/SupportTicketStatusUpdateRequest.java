package com.carbon.carbondet.dto;

import com.carbon.carbondet.enums.TicketStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SupportTicketStatusUpdateRequest(
        @NotNull(message = "Status is required")
        TicketStatus status,

        @Size(max = 4000, message = "Resolution message cannot exceed 4000 characters")
        String resolutionMessage,

        @Size(max = 1000, message = "Note cannot exceed 1000 characters")
        String note
) {}
