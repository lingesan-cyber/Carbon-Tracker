package com.carbon.carbondet.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Admin-specific Gemini tuning. The API key and model are shared with the Carbon chatbot;
 * AI Recommendations remain independently configured.
 */
@Component
@ConfigurationProperties(prefix = "carbon.admin.chatbot.gemini")
public class AdminChatbotGeminiProperties extends RoleChatbotGeminiPropertiesSupport {
}
