package com.carbon.carbondet.service;

import com.carbon.carbondet.config.RoleChatbotGeminiPropertiesSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shared Gemini HTTP client helper for role-specific AI assistants (Admin & Organization).
 * Uses x-goog-api-key header, model fallback sequence, safe error mapping, and key masking.
 */
public class RoleChatbotGeminiClientSupport {

    private static final Logger log = LoggerFactory.getLogger(RoleChatbotGeminiClientSupport.class);
    private static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    private static final String GEMINI_ENDPOINT_TEMPLATE =
            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";

    public record RoleGeminiChatResult(
            boolean success,
            String text,
            int statusCode,
            String errorCode,
            String errorMessage
    ) {}

    public record RoleChatContentTurn(String role, String text) {}

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public RoleChatbotGeminiClientSupport(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    public RoleChatbotGeminiClientSupport(ObjectMapper objectMapper, HttpClient httpClient) {
        this.objectMapper = objectMapper;
        this.httpClient = httpClient != null ? httpClient : HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public boolean isConfigured(RoleChatbotGeminiPropertiesSupport properties) {
        return properties != null && properties.isConfigured();
    }

    public RoleGeminiChatResult generateReply(
            RoleChatbotGeminiPropertiesSupport properties,
            String assistantName,
            String systemInstruction,
            List<RoleChatContentTurn> turns) {
        String label = (assistantName != null && !assistantName.isBlank())
                ? assistantName.trim()
                : "Carbon AI Assistant";

        if (!isConfigured(properties)) {
            return new RoleGeminiChatResult(
                    false,
                    null,
                    503,
                    "CHATBOT_NOT_CONFIGURED",
                    label + " API key is not configured on the backend."
            );
        }

        List<String> modelsToTry = buildModelSequence(properties);
        int timeoutSec = Math.min(40, Math.max(8, properties.getTimeoutSeconds()));
        int maxTokens = Math.min(1500, Math.max(150, properties.getMaxOutputTokens()));

        String lastErrorCode = "CHATBOT_UNAVAILABLE";
        String lastErrorMessage = label + " is temporarily unavailable. Please try again.";
        int lastStatus = 503;

        for (String model : modelsToTry) {
            GeminiHttpResponse httpResult = sendGenerateContent(
                    properties, model, systemInstruction, turns, timeoutSec, maxTokens);

            if (httpResult.success()) {
                String extracted = extractText(httpResult.body());
                if (extracted != null && !extracted.isBlank()) {
                    return new RoleGeminiChatResult(true, extracted.trim(), 200, null, null);
                }
                lastErrorCode = "CHATBOT_EMPTY_RESPONSE";
                lastErrorMessage = "Assistant returned an empty response. Please try again.";
                lastStatus = 503;
                continue;
            }

            lastStatus = httpResult.statusCode();
            if (httpResult.statusCode() == 400 || httpResult.statusCode() == 401 || httpResult.statusCode() == 403) {
                log.error("{} Gemini request rejected with HTTP {} on model '{}'",
                        label, httpResult.statusCode(), model);
                String code = (httpResult.statusCode() == 401 || httpResult.statusCode() == 403)
                        ? "CHATBOT_AUTH_FAILED"
                        : "CHATBOT_BAD_REQUEST";
                return new RoleGeminiChatResult(
                        false,
                        null,
                        503,
                        code,
                        label + " could not authenticate or process the request."
                );
            }

            if (httpResult.statusCode() == 429) {
                lastErrorCode = "CHATBOT_QUOTA_EXCEEDED";
                lastErrorMessage = label + " quota is temporarily reached. Please try again shortly.";
                log.warn("{} Gemini quota/rate limit on model '{}' (HTTP 429)", label, model);
            } else if (httpResult.statusCode() == 408) {
                lastErrorCode = "CHATBOT_TIMEOUT";
                lastErrorMessage = label + " took too long to respond. Please try again.";
                log.warn("{} Gemini timeout on model '{}'", label, model);
            } else {
                lastErrorCode = "CHATBOT_UNAVAILABLE";
                lastErrorMessage = label + " is temporarily unavailable. Please try again.";
                log.warn("{} Gemini failure on model '{}' (HTTP {}): {}",
                        label, model, httpResult.statusCode(), maskSensitive(httpResult.errorSummary(), properties));
            }
        }

        return new RoleGeminiChatResult(
                false,
                null,
                lastStatus == 429 ? 429 : 503,
                lastErrorCode,
                lastErrorMessage
        );
    }

    private List<String> buildModelSequence(RoleChatbotGeminiPropertiesSupport properties) {
        Set<String> ordered = new LinkedHashSet<>();
        if (properties.getModel() != null && !properties.getModel().isBlank()) {
            ordered.add(properties.getModel().trim());
        }
        ordered.addAll(properties.resolvedFallbackModels());
        if (ordered.isEmpty()) {
            ordered.add(DEFAULT_MODEL);
        }
        return new ArrayList<>(ordered);
    }

    private GeminiHttpResponse sendGenerateContent(
            RoleChatbotGeminiPropertiesSupport properties,
            String model,
            String systemInstruction,
            List<RoleChatContentTurn> turns,
            int timeoutSec,
            int maxTokens) {
        try {
            String url = GEMINI_ENDPOINT_TEMPLATE.formatted(model);

            List<Map<String, Object>> contents = new ArrayList<>();
            if (turns != null) {
                for (RoleChatContentTurn turn : turns) {
                    if (turn == null || turn.text() == null || turn.text().isBlank()) {
                        continue;
                    }
                    String geminiRole = "assistant".equalsIgnoreCase(turn.role()) ? "model" : "user";
                    contents.add(Map.of(
                            "role", geminiRole,
                            "parts", List.of(Map.of("text", turn.text()))
                    ));
                }
            }

            Map<String, Object> payload = new LinkedHashMap<>();
            if (systemInstruction != null && !systemInstruction.isBlank()) {
                payload.put("systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", systemInstruction))
                ));
            }
            payload.put("contents", contents);
            payload.put("generationConfig", Map.of(
                    "temperature", 0.4,
                    "topP", 0.9,
                    "maxOutputTokens", maxTokens
            ));

            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", properties.getApiKey().trim())
                    .timeout(Duration.ofSeconds(timeoutSec))
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return new GeminiHttpResponse(true, status, response.body(), null);
            }
            return new GeminiHttpResponse(false, status, null, summarizeBody(response.body()));
        } catch (HttpTimeoutException ex) {
            return new GeminiHttpResponse(false, 408, null, "Request timed out");
        } catch (Exception ex) {
            return new GeminiHttpResponse(false, 503, null, ex.getClass().getSimpleName());
        }
    }

    private String extractText(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                return null;
            }
            JsonNode parts = candidates.get(0).path("content").path("parts");
            if (!parts.isArray() || parts.isEmpty()) {
                return null;
            }
            StringBuilder text = new StringBuilder();
            for (JsonNode part : parts) {
                String chunk = part.path("text").asText("");
                if (!chunk.isEmpty()) {
                    text.append(chunk);
                }
            }
            return text.toString();
        } catch (Exception ex) {
            log.warn("Failed parsing role chatbot Gemini response: {}", ex.getMessage());
            return null;
        }
    }

    private String summarizeBody(String body) {
        if (body == null) {
            return "";
        }
        String singleLine = body.replaceAll("\\s+", " ").trim();
        return singleLine.length() > 220 ? singleLine.substring(0, 220) : singleLine;
    }

    String maskSensitive(String raw, RoleChatbotGeminiPropertiesSupport properties) {
        if (raw == null) {
            return "";
        }
        String masked = raw.replaceAll("(?i)(key|api_key|apiKey|x-goog-api-key)=([^&\\s]+)", "$1=***");
        if (properties != null && properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            masked = masked.replace(properties.getApiKey().trim(), "***");
        }
        return masked;
    }

    private record GeminiHttpResponse(boolean success, int statusCode, String body, String errorSummary) {}
}
