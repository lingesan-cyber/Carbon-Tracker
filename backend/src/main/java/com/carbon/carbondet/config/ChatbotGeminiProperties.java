package com.carbon.carbondet.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * Dedicated Gemini configuration exclusively for Carbon AI Assistant.
 * Intentionally isolated from AI Recommendations' gemini.* properties.
 */
@Component
@ConfigurationProperties(prefix = "carbon.chatbot.gemini")
@Getter
@Setter
public class ChatbotGeminiProperties {

    private String apiKey = "";
    private String model = "gemini-3.5-flash-lite";
    private String fallbackModels = "gemini-3.5-flash,gemini-flash-latest,gemini-flash-lite-latest";
    private int timeoutSeconds = 25;
    private int maxOutputTokens = 700;

    public boolean isConfigured() {
        if (apiKey == null) return false;
        String trimmed = apiKey.trim();
        if (trimmed.isEmpty()) return false;
        String upper = trimmed.toUpperCase();
        return !upper.startsWith("PASTE_")
                && !upper.startsWith("YOUR_")
                && !"CHANGEME".equals(upper);
    }

    public List<String> resolvedFallbackModels() {
        if (fallbackModels == null || fallbackModels.isBlank()) {
            return List.of();
        }
        return Arrays.stream(fallbackModels.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
