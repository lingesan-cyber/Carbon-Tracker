package com.carbon.carbondet.enums;

public enum ChatbotIntent {
    PERSONAL_EMISSION,
    PERSONAL_ACTIVITY,
    PERSONAL_GOAL,
    PERSONAL_COMPARISON,
    GENERAL_SUSTAINABILITY,
    APP_HELP,
    OTHER;

    public boolean requiresPersonalContext() {
        return this == PERSONAL_EMISSION
                || this == PERSONAL_ACTIVITY
                || this == PERSONAL_GOAL
                || this == PERSONAL_COMPARISON;
    }
}
