package com.carbon.carbondet.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Organization-specific Gemini tuning. The API key and model are shared with the Carbon chatbot;
 * AI Recommendations remain independently configured.
 */
@Component
@ConfigurationProperties(prefix = "carbon.org.chatbot.gemini")
public class OrganizationChatbotGeminiProperties extends RoleChatbotGeminiPropertiesSupport {
}
