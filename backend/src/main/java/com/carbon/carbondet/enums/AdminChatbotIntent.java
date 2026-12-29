package com.carbon.carbondet.enums;

public enum AdminChatbotIntent {
    PLATFORM_USER_STATS,
    PLATFORM_ORG_STATS,
    PLATFORM_EMISSION_ANALYTICS,
    PLATFORM_SUPPORT_STATS,
    PLATFORM_SUMMARY,
    GENERAL_SUSTAINABILITY,
    APP_HELP,
    OTHER;

    public boolean requiresPlatformContext() {
        return this == PLATFORM_USER_STATS
                || this == PLATFORM_ORG_STATS
                || this == PLATFORM_EMISSION_ANALYTICS
                || this == PLATFORM_SUPPORT_STATS
                || this == PLATFORM_SUMMARY;
    }
}
