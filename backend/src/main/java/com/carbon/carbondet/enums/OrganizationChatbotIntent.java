package com.carbon.carbondet.enums;

public enum OrganizationChatbotIntent {
    ORG_EMPLOYEE_STATS,
    ORG_EMISSION_ANALYTICS,
    ORG_ACTIVITY_RECORDS,
    ORG_GOAL_ANALYTICS,
    ORG_PROFILE_INFO,
    ORG_COMPARISON,
    GENERAL_SUSTAINABILITY,
    APP_HELP,
    OTHER;

    public boolean requiresOrgContext() {
        return switch (this) {
            case ORG_EMPLOYEE_STATS,
                 ORG_EMISSION_ANALYTICS,
                 ORG_ACTIVITY_RECORDS,
                 ORG_GOAL_ANALYTICS,
                 ORG_PROFILE_INFO,
                 ORG_COMPARISON -> true;
            case GENERAL_SUSTAINABILITY,
                 APP_HELP,
                 OTHER -> false;
        };
    }
}
