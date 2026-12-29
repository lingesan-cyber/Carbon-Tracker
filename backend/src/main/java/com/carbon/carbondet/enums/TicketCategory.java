package com.carbon.carbondet.enums;

public enum TicketCategory {
    TECHNICAL_ISSUE("Technical Issue / Bug Report"),
    LOGIN_REGISTRATION("Login & Registration"),
    FORGOT_PASSWORD_OTP("Forgot Password / OTP"),
    CARBON_TRACKING("Carbon Tracking"),
    DASHBOARD_ANALYTICS("Dashboard & Analytics"),
    GOALS_ACHIEVEMENTS("Goals & Achievements"),
    LEADERBOARD("Leaderboard"),
    LANGUAGE_TRANSLATION("Language & Translation"),
    FEATURE_REQUEST("Feature Request"),
    GENERAL_QUERY("General Query"),
    OTHER("Other");

    private final String displayName;

    TicketCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
