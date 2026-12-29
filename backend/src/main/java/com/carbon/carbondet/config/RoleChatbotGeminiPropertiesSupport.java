package com.carbon.carbondet.config;

import lombok.Getter;
import lombok.Setter;

import java.util.Arrays;
import java.util.List;

/**
 * Shared Gemini configuration support for role-specific AI assistants (Admin & Organization).
 * Role-specific settings remain separate while both assistants reuse the Carbon chatbot key and model.
 */
@Getter
@Setter
public abstract class RoleChatbotGeminiPropertiesSupport {

    private String apiKey = "";
    private String model = "gemini-3.5-flash-lite";
    private String fallbackModels = "gemini-3.5-flash,gemini-flash-latest,gemini-flash-lite-latest";
    private int timeoutSeconds = 25;
    private int maxOutputTokens = 700;

    public boolean isConfigured() {
        if (apiKey == null) {
            return false;
        }
        String trimmed = apiKey.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        String upper = trimmed.toUpperCase();
        return !upper.startsWith("PASTE_")
                && !upper.startsWith("YOUR_")
                && !upper.contains("CHANGEME");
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
