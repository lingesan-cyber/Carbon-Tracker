package com.carbon.carbondet.dto;

import java.util.List;

public record ChatbotStatusResponse(
        boolean available,
        List<String> suggestions
) {
}
