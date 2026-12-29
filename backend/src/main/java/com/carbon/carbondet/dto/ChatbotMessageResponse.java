package com.carbon.carbondet.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record ChatbotMessageResponse(
        String reply,
        String intent,
        List<String> suggestions,
        boolean aiAvailable,
        String errorCode,
        OffsetDateTime timestamp
) {
}
