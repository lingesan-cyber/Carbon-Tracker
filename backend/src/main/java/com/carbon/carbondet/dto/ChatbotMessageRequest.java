package com.carbon.carbondet.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChatbotMessageRequest(
        @NotBlank(message = "Message cannot be empty")
        @Size(max = 1000, message = "Message must not exceed 1000 characters")
        String message,

        @Size(max = 40, message = "Conversation history cannot exceed 40 turns")
        List<@Valid ConversationTurn> history,

        @Size(max = 16, message = "Language code must not exceed 16 characters")
        String language
) {
    public record ConversationTurn(
            @NotBlank(message = "Turn role is required")
            @Pattern(regexp = "^(user|assistant)$", message = "Turn role must be user or assistant")
            String role,

            @NotBlank(message = "Turn content is required")
            @Size(max = 8000, message = "Turn content must not exceed 8000 characters")
            String content
    ) {}
}
