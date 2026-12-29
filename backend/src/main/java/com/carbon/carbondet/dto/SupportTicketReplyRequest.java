package com.carbon.carbondet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SupportTicketReplyRequest(
        @NotBlank(message = "Reply message is required")
        @Size(max = 4000, message = "Reply message cannot exceed 4000 characters")
        String message,

        Boolean markInProgress
) {}
