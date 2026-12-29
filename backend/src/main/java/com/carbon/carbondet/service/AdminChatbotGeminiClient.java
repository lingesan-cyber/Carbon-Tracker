package com.carbon.carbondet.service;

import com.carbon.carbondet.config.AdminChatbotGeminiProperties;
import com.carbon.carbondet.service.RoleChatbotGeminiClientSupport.RoleChatContentTurn;
import com.carbon.carbondet.service.RoleChatbotGeminiClientSupport.RoleGeminiChatResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.util.List;

/**
 * Admin Gemini client with role-specific tuning and shared Carbon chatbot credentials.
 */
@Service
public class AdminChatbotGeminiClient {

    private static final String ASSISTANT_LABEL = "Admin AI Assistant";

    private final AdminChatbotGeminiProperties properties;
    private final RoleChatbotGeminiClientSupport clientSupport;

    @Autowired
    public AdminChatbotGeminiClient(AdminChatbotGeminiProperties properties, ObjectMapper objectMapper) {
        this(properties, new RoleChatbotGeminiClientSupport(objectMapper));
    }

    public AdminChatbotGeminiClient(
            AdminChatbotGeminiProperties properties,
            ObjectMapper objectMapper,
            HttpClient httpClient) {
        this(properties, new RoleChatbotGeminiClientSupport(objectMapper, httpClient));
    }

    public AdminChatbotGeminiClient(
            AdminChatbotGeminiProperties properties,
            RoleChatbotGeminiClientSupport clientSupport) {
        this.properties = properties;
        this.clientSupport = clientSupport;
    }

    public boolean isConfigured() {
        return clientSupport.isConfigured(properties);
    }

    public RoleGeminiChatResult generateReply(String systemInstruction, List<RoleChatContentTurn> turns) {
        return clientSupport.generateReply(properties, ASSISTANT_LABEL, systemInstruction, turns);
    }
}
