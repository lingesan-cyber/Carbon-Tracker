package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ChatbotMessageRequest.ConversationTurn;
import com.carbon.carbondet.enums.AdminChatbotIntent;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic backend intent classifier for routing Admin AI Assistant queries.
 * Separates platform user stats, organization stats, emission analytics, support ticket stats,
 * and overall platform summaries while supporting multi-turn follow-ups and excluding
 * general sustainability or app-help queries from unnecessary platform DB injection.
 */
@Service
public class AdminChatbotIntentClassifier {

    private static final Pattern FOLLOW_UP_PHRASES = Pattern.compile(
            "\\b(what about|how about|and about|what of|and for|previous month|last month|this month"
                    + "|previous week|last week|this week|yesterday|today|compare|comparison|breakdown"
                    + "|details|more details|elaborate|it|that|those|them|same)\\b"
    );

    private static final Pattern LIVE_METRICS_CUES = Pattern.compile(
            "\\b(how many|count|total|totals|number of|stats|statistics|analytics|metrics|summary|overview"
                    + "|breakdown|compare|comparison|top|most|highest|active|inactive|pending|approved"
                    + "|rejected|open|resolved|closed|in progress|in_progress|submitted|registered|trend)\\b"
    );

    private static final Pattern PURE_GENERAL_CONCEPT = Pattern.compile(
            "\\b(what is carbon footprint|global warming|climate change|deforestation"
                    + "|carbon neutral|net zero|greenhouse|fossil fuel|methane|ozone)\\b"
    );

    private final ChatbotQueryParser queryParser;

    @Autowired
    public AdminChatbotIntentClassifier(ChatbotQueryParser queryParser) {
        this.queryParser = queryParser != null ? queryParser : new ChatbotQueryParser();
    }

    public AdminChatbotIntentClassifier() {
        this(new ChatbotQueryParser());
    }

    public AdminChatbotIntent classify(String message, List<ConversationTurn> history) {
        String text = normalize(message);
        if (text.isEmpty()) {
            return AdminChatbotIntent.OTHER;
        }

        ParsedQuery parsedQuery = queryParser.parse(message, history);

        boolean asksLiveMetrics = LIVE_METRICS_CUES.matcher(text).find();
        boolean asksHowManyOrStats = containsAny(text,
                "how many", "count", "total", "totals", "number of", "stats", "statistics",
                "analytics", "metrics", "summary", "overview", "breakdown", "compare",
                "comparison", "which organization", "top org", "most employees");
        boolean isExplicitGeneral = containsAny(text, "general tips", "in general", "globally", "worldwide");
        boolean isPureGeneral = PURE_GENERAL_CONCEPT.matcher(text).find() && !asksLiveMetrics && !mentionsPlatformScope(text);

        if (isPureGeneral) {
            return AdminChatbotIntent.GENERAL_SUSTAINABILITY;
        }

        boolean isAppHelp = isAppHelpQuery(text) && !asksHowManyOrStats;
        if (isAppHelp) {
            return AdminChatbotIntent.APP_HELP;
        }

        if (!isExplicitGeneral) {
            AdminChatbotIntent explicitDomain = detectExplicitPlatformIntent(text, parsedQuery);
            if (explicitDomain != null) {
                return explicitDomain;
            }
        }

        AdminChatbotIntent priorPlatformIntent = findLastPlatformIntent(history);
        boolean isFollowUp = priorPlatformIntent != null
                && !isPureGeneral
                && !isExplicitGeneral
                && (FOLLOW_UP_PHRASES.matcher(text).find()
                    || ((parsedQuery.hasDateOrRange() || parsedQuery.hasCategories()) && isShortFragment(text)));

        if (isFollowUp) {
            if (parsedQuery.hasCategories() && priorPlatformIntent == AdminChatbotIntent.PLATFORM_SUMMARY) {
                return AdminChatbotIntent.PLATFORM_EMISSION_ANALYTICS;
            }
            return priorPlatformIntent;
        }

        if (!isExplicitGeneral && (parsedQuery.hasDateOrRange() || parsedQuery.hasCategories())
                && containsAny(text, "emission", "emissions", "co2", "co2e", "activity", "activities", "carbon")) {
            return AdminChatbotIntent.PLATFORM_EMISSION_ANALYTICS;
        }

        if (isGeneralSustainabilityQuery(text)) {
            return AdminChatbotIntent.GENERAL_SUSTAINABILITY;
        }

        if (isAppHelpQuery(text)) {
            return AdminChatbotIntent.APP_HELP;
        }

        return AdminChatbotIntent.OTHER;
    }

    private AdminChatbotIntent detectExplicitPlatformIntent(String text, ParsedQuery parsedQuery) {
        boolean wantsSummary = mentionsPlatformSummary(text);
        boolean wantsUsers = mentionsUserStats(text);
        boolean wantsOrgs = mentionsOrgStats(text);
        boolean wantsEmissions = mentionsEmissionAnalytics(text, parsedQuery);
        boolean wantsSupport = mentionsSupportStats(text);

        // "Which organization has the most employees?" or "organization employees" is org-focused unless user-account breakdown is also requested.
        if (wantsOrgs && !containsAny(text, "standalone", "individual user", "admin account", "admins", "registered user", "active user", "inactive user")) {
            if (containsAny(text, "most employees", "top org", "top organization", "largest org", "largest organization",
                    "by employees", "employee count")) {
                wantsUsers = false;
            }
        }

        if (wantsSummary) {
            return AdminChatbotIntent.PLATFORM_SUMMARY;
        }

        int matchedDomains = (wantsUsers ? 1 : 0)
                + (wantsOrgs ? 1 : 0)
                + (wantsEmissions ? 1 : 0)
                + (wantsSupport ? 1 : 0);

        if (matchedDomains >= 2) {
            return AdminChatbotIntent.PLATFORM_SUMMARY;
        }
        if (wantsSupport) {
            return AdminChatbotIntent.PLATFORM_SUPPORT_STATS;
        }
        if (wantsOrgs) {
            return AdminChatbotIntent.PLATFORM_ORG_STATS;
        }
        if (wantsUsers) {
            return AdminChatbotIntent.PLATFORM_USER_STATS;
        }
        if (wantsEmissions) {
            return AdminChatbotIntent.PLATFORM_EMISSION_ANALYTICS;
        }
        return null;
    }

    private AdminChatbotIntent findLastPlatformIntent(List<ConversationTurn> history) {
        if (history == null || history.isEmpty()) {
            return null;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            ConversationTurn turn = history.get(i);
            if (turn == null || !"user".equalsIgnoreCase(turn.role())) {
                continue;
            }
            String normalized = normalize(turn.content());
            if (normalized.isEmpty() || PURE_GENERAL_CONCEPT.matcher(normalized).find()) {
                continue;
            }
            AdminChatbotIntent explicit = detectExplicitPlatformIntent(normalized, queryParser.parse(turn.content(), List.of()));
            if (explicit != null) {
                return explicit;
            }
        }
        return null;
    }

    private boolean mentionsPlatformSummary(String text) {
        return containsAny(text,
                "platform summary", "platform overview", "system summary", "system overview",
                "overall platform", "overall stats", "overall statistics", "executive summary",
                "how is the platform", "platform status", "platform health", "full summary",
                "everything on the platform", "all platform stats");
    }

    private boolean mentionsUserStats(String text) {
        return containsAny(text,
                "user", "users", "admin account", "admins", "administrators",
                "standalone", "individual user", "individual accounts",
                "registered", "registrations", "signups", "sign-ups", "accounts");
    }

    private boolean mentionsOrgStats(String text) {
        String withoutEmployeePhrase = text
                .replace("organization employees", " ")
                .replace("organization employee", " ")
                .replace("organisation employees", " ")
                .replace("organisation employee", " ")
                .replace("org employees", " ")
                .replace("org employee", " ");
        return containsAny(withoutEmployeePhrase,
                "organization", "organizations", "organisation", "organisations", "org", "orgs",
                "verification", "verifications", "approved", "pending application", "rejected",
                "most employees", "by employees", "industries", "industry");
    }

    private boolean mentionsEmissionAnalytics(String text, ParsedQuery parsedQuery) {
        boolean hasEmissionWords = containsAny(text,
                "emission", "emissions", "co2", "co2e", "carbon", "activity", "activities",
                "logged", "footprint", "category breakdown", "top category", "highest category");
        boolean hasPlatformOrMetricContext = mentionsPlatformScope(text)
                || LIVE_METRICS_CUES.matcher(text).find()
                || (parsedQuery != null && (parsedQuery.hasDateOrRange() || parsedQuery.hasCategories()));
        return hasEmissionWords && hasPlatformOrMetricContext && !PURE_GENERAL_CONCEPT.matcher(text).find();
    }

    private boolean mentionsSupportStats(String text) {
        return containsAny(text,
                "support ticket", "support tickets", "ticket", "tickets", "support stats",
                "support queue", "open ticket", "in progress", "in_progress", "resolved",
                "high priority", "high-priority", "helpdesk");
    }

    private boolean mentionsPlatformScope(String text) {
        return containsAny(text,
                "platform", "system", "all users", "across the app", "across carbon tracker",
                "sitewide", "site-wide", "this month", "last month", "this week", "last week");
    }

    private boolean isAppHelpQuery(String text) {
        return containsAny(text,
                "how to use", "how do i", "how can i", "where can i", "admin portal",
                "verification workflow", "how does verification", "what features",
                "what can you do", "what can admin ai", "manage organizations", "manage users",
                "forgot password", "role permissions");
    }

    private boolean isGeneralSustainabilityQuery(String text) {
        return containsAny(text,
                "carbon footprint", "global warming", "climate change", "deforestation",
                "renewable", "solar", "wind energy", "carbon neutral", "net zero",
                "greenhouse", "fossil fuel", "recycling", "compost", "electric vehicle",
                "public transport", "sustainability", "sustainable", "methane", "ozone",
                "reduce emissions", "lower emissions");
    }

    private boolean isShortFragment(String text) {
        return text.split("\\s+").length <= 6;
    }

    private String normalize(String input) {
        if (input == null) {
            return "";
        }
        return input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private boolean containsAny(String text, String... phrases) {
        for (String phrase : phrases) {
            if (text.contains(phrase)) {
                return true;
            }
        }
        return false;
    }
}
