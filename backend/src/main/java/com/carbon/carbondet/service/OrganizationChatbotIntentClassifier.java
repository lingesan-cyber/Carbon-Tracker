package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ChatbotMessageRequest.ConversationTurn;
import com.carbon.carbondet.enums.OrganizationChatbotIntent;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic backend intent classifier for Organization AI Assistant queries.
 * Separates employee stats, emission analytics, activity records, goals, profile/verification,
 * and comparisons while preserving multi-turn follow-up context and keeping general sustainability
 * questions out of organization DB retrieval.
 */
@Service
public class OrganizationChatbotIntentClassifier {

    private static final Pattern ORG_PRONOUNS_OR_NOUNS = Pattern.compile(
            "\\b(our|we|us|org|organization|organisation|company|corporate|team|staff|workforce|employees?|department|departments)\\b"
    );

    private static final Pattern FOLLOW_UP_REFERENCES = Pattern.compile(
            "\\b(it|that|those|them|that category|that employee|that month|this activity|that goal|previous day|day before|prior day"
                    + "|previous month|last month|reduce it|lower it|improve it|improve|why|explain more|details"
                    + "|what about|how about|and about|both days|same)\\b"
                    + "|\\bthis\\b(?!\\s+(?:month|week|year|carbon tracker|tracker|app|platform|tool|website|system|portal))"
    );

    private static final Pattern NON_FRAGMENT_INTERROGATIVE = Pattern.compile(
            "^(?:what is|what are|how does|how do|why does|why do|explain|define|tell me about)\\b"
    );

    private final ChatbotQueryParser queryParser;

    @Autowired
    public OrganizationChatbotIntentClassifier(ChatbotQueryParser queryParser) {
        this.queryParser = queryParser != null ? queryParser : new ChatbotQueryParser();
    }

    public OrganizationChatbotIntentClassifier() {
        this(new ChatbotQueryParser());
    }

    public OrganizationChatbotIntent classify(String message, List<ConversationTurn> history) {
        String text = normalize(message);
        if (text.isEmpty()) {
            return OrganizationChatbotIntent.OTHER;
        }

        ParsedQuery parsedQuery = queryParser.parse(message, history);
        boolean isGeneralSustainability = isGeneralSustainabilityQuery(text);
        boolean isPureGeneralConcept = isPureGeneralSustainabilityConcept(text);
        boolean hasOrgCue = hasOrgCue(text);
        boolean isExplicitGeneral = !hasOrgCue
                && containsAny(text, "general tips", "in general", "globally", "worldwide");

        boolean isAppHelpQuery = containsAny(text,
                "how to use", "carbon tracker", "how do i add", "how to add employee",
                "how to invite", "where can i", "organization portal", "org portal",
                "advantage of", "forgot password", "how to export");

        boolean mentionsProfile = mentionsProfileInfo(text);
        boolean mentionsComparison = mentionsComparison(text);
        boolean mentionsGoal = mentionsGoal(text);
        boolean mentionsEmployee = mentionsEmployeeStats(text);
        boolean mentionsActivity = mentionsActivityRecords(text);
        boolean mentionsEmission = mentionsEmissionAnalytics(text);

        boolean hasSpecificOrgDataTopic = !isExplicitGeneral
                && (hasOrgCue || mentionsProfile || mentionsEmployee || mentionsGoal
                        || mentionsComparison || mentionsActivity
                        || (mentionsEmission && hasExplicitOrgMetricPhrase(text))
                        || parsedQuery.hasSpecificDates());

        if (isAppHelpQuery && !mentionsProfile && !mentionsEmployee && !mentionsGoal && !mentionsEmission && !mentionsActivity) {
            return OrganizationChatbotIntent.APP_HELP;
        }

        OrganizationChatbotIntent priorOrgIntent = findLastOrgIntent(history);
        boolean hasFollowUpPhrase = FOLLOW_UP_REFERENCES.matcher(text).find();
        boolean hasDateOrCategoryFollowUp = !isGeneralSustainability
                && !isAppHelpQuery
                && (parsedQuery.hasDateOrRange() || parsedQuery.hasCategories() || parsedQuery.hasActivityKeywords())
                && isShortFollowUpFragment(text);
        boolean isFollowUpToOrg = priorOrgIntent != null
                && !isPureGeneralConcept
                && !isExplicitGeneral
                && (hasFollowUpPhrase || hasDateOrCategoryFollowUp);

        if ((hasSpecificOrgDataTopic || isFollowUpToOrg) && !isExplicitGeneral) {
            if (isAppHelpQuery && !hasOrgCue && !mentionsProfile) {
                return OrganizationChatbotIntent.APP_HELP;
            }
            if (mentionsComparison) {
                return OrganizationChatbotIntent.ORG_COMPARISON;
            }
            if (mentionsProfile) {
                return OrganizationChatbotIntent.ORG_PROFILE_INFO;
            }
            if (mentionsGoal) {
                return OrganizationChatbotIntent.ORG_GOAL_ANALYTICS;
            }
            if (mentionsEmployee && !mentionsEmissionAnalyticsFocus(text) && !mentionsActivityRecordsOnly(text)) {
                return OrganizationChatbotIntent.ORG_EMPLOYEE_STATS;
            }
            if (mentionsActivity) {
                return OrganizationChatbotIntent.ORG_ACTIVITY_RECORDS;
            }
            if (mentionsEmission) {
                return OrganizationChatbotIntent.ORG_EMISSION_ANALYTICS;
            }
            if (mentionsEmployee) {
                return OrganizationChatbotIntent.ORG_EMPLOYEE_STATS;
            }
            if (isFollowUpToOrg) {
                return priorOrgIntent;
            }
            if (parsedQuery.hasDateOrRange() || parsedQuery.hasCategories() || parsedQuery.hasActivityKeywords()) {
                return OrganizationChatbotIntent.ORG_EMISSION_ANALYTICS;
            }
        }

        if (isAppHelpQuery) {
            return OrganizationChatbotIntent.APP_HELP;
        }

        if (isGeneralSustainability) {
            return OrganizationChatbotIntent.GENERAL_SUSTAINABILITY;
        }

        if (isFollowUpToOrg) {
            return priorOrgIntent;
        }

        return OrganizationChatbotIntent.OTHER;
    }

    private OrganizationChatbotIntent findLastOrgIntent(List<ConversationTurn> history) {
        if (history == null || history.isEmpty()) {
            return null;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            ConversationTurn turn = history.get(i);
            if (turn == null || !"user".equalsIgnoreCase(turn.role())) {
                continue;
            }
            String normalized = normalize(turn.content());
            if (isPureGeneralSustainabilityConcept(normalized)) {
                continue;
            }
            if (mentionsComparison(normalized) && (hasOrgCue(normalized) || mentionsEmissionAnalytics(normalized))) {
                return OrganizationChatbotIntent.ORG_COMPARISON;
            }
            if (mentionsProfileInfo(normalized)) {
                return OrganizationChatbotIntent.ORG_PROFILE_INFO;
            }
            if (mentionsGoal(normalized) && (hasOrgCue(normalized) || containsAny(normalized, "goal", "goals", "target"))) {
                return OrganizationChatbotIntent.ORG_GOAL_ANALYTICS;
            }
            if (mentionsEmployeeStats(normalized)
                    && !mentionsEmissionAnalyticsFocus(normalized)
                    && !mentionsActivityRecordsOnly(normalized)) {
                return OrganizationChatbotIntent.ORG_EMPLOYEE_STATS;
            }
            if (mentionsActivityRecords(normalized)) {
                return OrganizationChatbotIntent.ORG_ACTIVITY_RECORDS;
            }
            if (mentionsEmployeeStats(normalized)) {
                return OrganizationChatbotIntent.ORG_EMPLOYEE_STATS;
            }
            if (mentionsEmissionAnalytics(normalized) && (hasOrgCue(normalized) || hasExplicitOrgMetricPhrase(normalized))) {
                return OrganizationChatbotIntent.ORG_EMISSION_ANALYTICS;
            }
        }
        return null;
    }

    private boolean hasOrgCue(String text) {
        return ORG_PRONOUNS_OR_NOUNS.matcher(text).find();
    }

    private boolean mentionsProfileInfo(String text) {
        return containsAny(text,
                "verification status", "verified", "approved", "approval status",
                "organization status", "account status", "registered", "registration date",
                "created at", "when did we join", "when was our organization",
                "organization profile", "org profile", "company profile", "organization info",
                "company info", "organization details", "industry", "organization type");
    }

    private boolean mentionsComparison(String text) {
        return containsAny(text,
                "compare", "comparison", "versus", " vs ", "previous month", "last month", "vs last",
                "improving", "improvement", "increasing", "decreasing", "reducing", "trend",
                "monthly trend", "month over month", "month-over-month", "increased the most", "difference between");
    }

    private boolean mentionsGoal(String text) {
        return containsAny(text,
                "goal", "goals", "target", "targets", "on track", "completion", "completed goal",
                "active goal", "reduce percentage", "goal progress", "milestone");
    }

    private boolean mentionsEmployeeStats(String text) {
        return containsAny(text,
                "how many employees", "total employees", "employee count", "active employees",
                "inactive employees", "joined this month", "new employees", "latest employees",
                "recent employees", "employees with activities", "employees logged", "logged activities",
                "staff", "headcount", "workforce", "team members", "list employees", "employee list",
                "employees", "employee");
    }

    private boolean mentionsActivityRecords(String text) {
        return containsAny(text,
                "activities", "activity", "did employees log", "employees log", "logged on",
                "logs", "entries", "records", "recent activities", "show activities",
                "which activity", "which category", "highest category", "top category",
                "biggest source", "activity breakdown");
    }

    private boolean mentionsEmissionAnalytics(String text) {
        return containsAny(text,
                "total emission", "total carbon", "how much carbon", "how much emission",
                "how much co2", "emission", "emissions", "emit", "emitted", "co2", "co2e",
                "carbon footprint", "this month", "this week", "today", "yesterday",
                "average emission", "average per employee", "highest emitting", "highest-emitting",
                "top emitting", "most emissions", "breakdown", "category breakdown");
    }

    private boolean mentionsEmissionAnalyticsFocus(String text) {
        return containsAny(text,
                "highest emitting", "highest-emitting", "top emitting", "most emissions",
                "total emission", "total carbon", "emission", "emissions", "co2", "co2e",
                "average per employee", "carbon footprint");
    }

    private boolean mentionsActivityRecordsOnly(String text) {
        return containsAny(text, "what activities", "which activities", "activities did", "show activities", "activity logs", "logged on")
                && !containsAny(text, "how many employees", "active employees", "inactive employees", "joined this month", "employees with activities");
    }

    private boolean hasExplicitOrgMetricPhrase(String text) {
        return containsAny(text,
                "total emission", "total carbon", "this month", "this week", "today", "yesterday",
                "last month", "previous month", "average per employee", "highest emitting",
                "top emitting", "category breakdown", "all-time", "all time");
    }

    private boolean isPureGeneralSustainabilityConcept(String text) {
        return !hasOrgCue(text) && containsAny(text,
                "global warming", "climate change", "deforestation",
                "carbon neutral", "net zero", "greenhouse", "fossil fuel",
                "methane", "ozone", "what is carbon footprint", "what is a carbon footprint");
    }

    private boolean isGeneralSustainabilityQuery(String text) {
        return containsAny(text,
                "carbon footprint", "global warming", "climate change", "deforestation",
                "renewable", "solar", "wind energy", "carbon neutral", "net zero",
                "greenhouse", "co2", "sustainability", "sustainable", "electricity",
                "fossil fuel", "recycling", "compost", "electric vehicle", "public transport",
                "emissions", "environment", "eco", "methane", "ozone");
    }

    private boolean isShortFollowUpFragment(String text) {
        if (NON_FRAGMENT_INTERROGATIVE.matcher(text).find()) {
            return false;
        }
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
