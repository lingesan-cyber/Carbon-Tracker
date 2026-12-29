package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ChatbotMessageRequest.ConversationTurn;
import com.carbon.carbondet.enums.ChatbotIntent;
import com.carbon.carbondet.service.ChatbotQueryParser.ParsedQuery;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic backend intent classifier for routing chatbot queries safely.
 * Keeps database retrieval allowlisted, separates activity-log vs emission-summary queries,
 * and ensures multi-turn follow-up questions inherit personal context when referring
 * to earlier personal answers via pronouns, dates, or categories.
 */
@Service
public class ChatbotIntentClassifier {

    private static final Pattern PERSONAL_PRONOUNS = Pattern.compile(
            "\\b(my|mine|i|i'm|ive|i've|me|enoda|ennoda|naan|mera|meri|mujhe)\\b"
    );

    private static final Pattern FOLLOW_UP_REFERENCES = Pattern.compile(
            "\\b(it|that|those|them|that category|this activity|that goal|previous day|day before|prior day"
                    + "|previous month|last month|reduce it|lower it|improve it|improve|why|explain more|details"
                    + "|what about|how about|and about|both days|same)\\b"
                    + "|\\bthis\\b(?!\\s+(?:month|week|year|carbon tracker|tracker|app|platform|tool|website|system))"
    );

    private static final Pattern NON_FRAGMENT_INTERROGATIVE = Pattern.compile(
            "^(?:what is|what are|how does|how do|why does|why do|explain|define|tell me about)\\b"
    );

    private final ChatbotQueryParser queryParser;

    @Autowired
    public ChatbotIntentClassifier(ChatbotQueryParser queryParser) {
        this.queryParser = queryParser != null ? queryParser : new ChatbotQueryParser();
    }

    public ChatbotIntentClassifier() {
        this(new ChatbotQueryParser());
    }

    public ChatbotIntent classify(String message, List<ConversationTurn> history) {
        String text = normalize(message);
        if (text.isEmpty()) {
            return ChatbotIntent.OTHER;
        }

        ParsedQuery parsedQuery = queryParser.parse(message, history);
        boolean isGeneralSustainability = isGeneralSustainabilityQuery(text);
        boolean isPureGeneralConcept = isPureGeneralSustainabilityConcept(text);
        boolean isExplicitGeneral = !hasPersonalPronounOrPossessive(text)
                && containsAny(text, "general tips", "in general", "globally", "worldwide");

        boolean isAppHelpQuery = containsAny(text,
                "how to use", "carbon tracker", "how do i log", "how to add activity",
                "where can i", "leaderboard", "badge", "badges", "dashboard", "support ticket", "forgot password");

        boolean hasPersonalPronoun = hasPersonalPronounOrCue(text);
        boolean hasRankingPersonalCue = !isExplicitGeneral && containsAny(text,
                "which activity", "which category", "highest category", "category is highest",
                "top category", "most emissions", "highest emission", "biggest source",
                "activity should i reduce");
        boolean hasExplicitPersonalCue = hasPersonalPronoun || hasRankingPersonalCue;

        if (isAppHelpQuery && !hasPersonalPronoun) {
            return ChatbotIntent.APP_HELP;
        }

        ChatbotIntent priorPersonalIntent = findLastPersonalIntent(history);
        boolean hasFollowUpPhrase = FOLLOW_UP_REFERENCES.matcher(text).find();
        boolean hasDateOrCategoryFollowUp = !isGeneralSustainability
                && !isAppHelpQuery
                && (parsedQuery.hasDateOrRange() || parsedQuery.hasCategories() || parsedQuery.hasActivityKeywords())
                && isShortFollowUpFragment(text);
        boolean isFollowUpToPersonal = priorPersonalIntent != null
                && !isPureGeneralConcept
                && (hasFollowUpPhrase || hasDateOrCategoryFollowUp);

        boolean mentionsComparison = mentionsComparison(text);
        boolean mentionsGoal = mentionsGoal(text);
        boolean mentionsActivityLog = mentionsActivityLog(text);
        boolean mentionsEmission = mentionsEmissionSummary(text);

        if ((hasExplicitPersonalCue || isFollowUpToPersonal) && !isExplicitGeneral) {
            if (isAppHelpQuery) {
                return ChatbotIntent.APP_HELP;
            }
            if (mentionsComparison) {
                return ChatbotIntent.PERSONAL_COMPARISON;
            }
            if (mentionsGoal) {
                return ChatbotIntent.PERSONAL_GOAL;
            }
            if (mentionsActivityLog) {
                return ChatbotIntent.PERSONAL_ACTIVITY;
            }
            if (mentionsEmission) {
                return ChatbotIntent.PERSONAL_EMISSION;
            }
            if (isFollowUpToPersonal) {
                return priorPersonalIntent;
            }
            if (parsedQuery.hasDateOrRange() || parsedQuery.hasCategories() || parsedQuery.hasActivityKeywords()) {
                return ChatbotIntent.PERSONAL_EMISSION;
            }
        }

        if (isAppHelpQuery) {
            return ChatbotIntent.APP_HELP;
        }

        if (isGeneralSustainability) {
            return ChatbotIntent.GENERAL_SUSTAINABILITY;
        }

        if (isFollowUpToPersonal) {
            return priorPersonalIntent;
        }

        return ChatbotIntent.OTHER;
    }

    private ChatbotIntent findLastPersonalIntent(List<ConversationTurn> history) {
        if (history == null || history.isEmpty()) {
            return null;
        }
        for (int i = history.size() - 1; i >= 0; i--) {
            ConversationTurn turn = history.get(i);
            if (turn == null || !"user".equalsIgnoreCase(turn.role())) {
                continue;
            }
            String normalized = normalize(turn.content());
            if (!hasPersonalPronounOrCue(normalized) && !containsAny(normalized,
                    "which activity", "which category", "highest category", "category is highest",
                    "top category", "most emissions")) {
                continue;
            }
            if (mentionsComparison(normalized)) {
                return ChatbotIntent.PERSONAL_COMPARISON;
            }
            if (mentionsGoal(normalized)) {
                return ChatbotIntent.PERSONAL_GOAL;
            }
            if (mentionsActivityLog(normalized)) {
                return ChatbotIntent.PERSONAL_ACTIVITY;
            }
            if (mentionsEmissionSummary(normalized)) {
                return ChatbotIntent.PERSONAL_EMISSION;
            }
        }
        return null;
    }

    private boolean hasPersonalPronounOrPossessive(String text) {
        return PERSONAL_PRONOUNS.matcher(text).find();
    }

    private boolean hasPersonalPronounOrCue(String text) {
        return hasPersonalPronounOrPossessive(text)
                || text.contains("evalo")
                || text.contains("evlo")
                || text.contains("kitna");
    }

    private boolean mentionsComparison(String text) {
        return containsAny(text,
                "compare", "comparison", "versus", " vs ", "previous month", "last month", "vs last",
                "improving", "improvement", "increasing", "decreasing", "reducing", "trend",
                "monthly trend", "month over month", "increased the most", "difference between");
    }

    private boolean mentionsGoal(String text) {
        return containsAny(text,
                "goal", "goals", "target", "on track", "completion", "failed goal",
                "completed goal", "reduce percentage", "goal progress", "milestone");
    }

    private boolean mentionsActivityLog(String text) {
        return containsAny(text,
                "which activity", "which category", "highest category", "category is highest",
                "top category", "most emissions", "highest emission", "biggest source",
                "activity should i reduce", "activities", "activity", "did i log", "logged",
                "logs", "entries", "what did i eat", "what did i do", "list my", "show logs");
    }

    private boolean mentionsEmissionSummary(String text) {
        return containsAny(text,
                "total emission", "total carbon", "how much carbon", "how much emission",
                "how much co2", "how much did i emit", "emission", "emissions", "emit", "emitted",
                "co2", "co2e", "generate", "generated", "this month", "this week", "today",
                "yesterday", "average daily", "daily emission", "weekly emission", "monthly emission",
                "my footprint", "carbon footprint", "breakdown");
    }

    private boolean isPureGeneralSustainabilityConcept(String text) {
        return containsAny(text,
                "global warming", "climate change", "deforestation",
                "carbon neutral", "net zero", "greenhouse", "fossil fuel",
                "methane", "ozone", "what is carbon footprint");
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
