package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ChatbotMessageRequest.ConversationTurn;
import com.carbon.carbondet.service.RoleChatbotGeminiClientSupport.RoleChatContentTurn;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reusable conversation history normalization, sanitization, condensation,
 * and bounding helper for role-based AI assistants.
 */
@Component
public class ChatbotHistorySupport {

    public static final int MAX_RECENT_TURNS = 10;
    public static final int MAX_USER_TURN_CHARS = 1000;
    public static final int MAX_ASSISTANT_TURN_CHARS = 1200;
    public static final int MAX_SUMMARY_CHARS = 1200;
    public static final int MAX_TOTAL_HISTORY_CHARS = 8000;

    private static final String CONDENSED_MARKER = "\n...[details condensed]...";
    private static final Pattern VERIFIED_DATA_BLOCK_PATTERN = Pattern.compile(
            "(?is)<verified_(?:admin|organization|user)_data>.*?</verified_(?:admin|organization|user)_data>");
    private static final Pattern VERIFIED_DATA_TAG_REMNANT_PATTERN = Pattern.compile(
            "(?i)</?verified_(?:admin|organization|user)_data>");
    private static final Pattern KEY_FACT_LINE_PATTERN = Pattern.compile(
            "(\\d|\\*\\*|%|\\bkg\\b|\\btonnes?\\b|^\\s*[-*•#])", Pattern.CASE_INSENSITIVE);

    public record BoundedHistory(List<ConversationTurn> recentTurns, String earlierSummary) {}

    /**
     * Normalizes roles, strips echoed verified-data tags from untrusted history,
     * merges accidental consecutive same-role turns, and drops a duplicate trailing
     * user turn caused by client retry duplication.
     */
    public List<ConversationTurn> normalizeHistory(List<ConversationTurn> history, String currentUserMessage) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        String trimmedCurrent = currentUserMessage != null ? currentUserMessage.trim() : null;
        List<ConversationTurn> normalized = new ArrayList<>();
        for (ConversationTurn turn : history) {
            if (turn == null || turn.content() == null) {
                continue;
            }
            String cleaned = stripVerifiedDataTags(turn.content()).trim();
            if (cleaned.isEmpty()) {
                continue;
            }
            String role = "assistant".equalsIgnoreCase(turn.role()) ? "assistant" : "user";
            if (!normalized.isEmpty()) {
                ConversationTurn prev = normalized.get(normalized.size() - 1);
                if (prev.role().equals(role)) {
                    normalized.set(normalized.size() - 1, new ConversationTurn(role, prev.content() + "\n" + cleaned));
                    continue;
                }
            }
            normalized.add(new ConversationTurn(role, cleaned));
        }

        if (!normalized.isEmpty() && trimmedCurrent != null) {
            ConversationTurn last = normalized.get(normalized.size() - 1);
            if ("user".equals(last.role()) && last.content().equals(trimmedCurrent)) {
                normalized.remove(normalized.size() - 1);
            }
        }
        return normalized;
    }

    /**
     * Retains the most recent conversation turns within per-turn and total character budgets,
     * and summarizes older turns beyond the recent window so long multi-turn chats stay bounded.
     */
    public BoundedHistory boundHistory(List<ConversationTurn> normalizedHistory) {
        if (normalizedHistory == null || normalizedHistory.isEmpty()) {
            return new BoundedHistory(List.of(), null);
        }

        int splitIndex = Math.max(0, normalizedHistory.size() - MAX_RECENT_TURNS);
        if (splitIndex > 0 && "assistant".equals(normalizedHistory.get(splitIndex).role())
                && splitIndex + 1 < normalizedHistory.size()) {
            splitIndex++;
        }

        List<ConversationTurn> olderTurns = new ArrayList<>(normalizedHistory.subList(0, splitIndex));
        List<ConversationTurn> condensedRecent = new ArrayList<>();
        for (int i = splitIndex; i < normalizedHistory.size(); i++) {
            ConversationTurn turn = normalizedHistory.get(i);
            String condensed = "assistant".equals(turn.role())
                    ? condenseAssistantContent(turn.content(), MAX_ASSISTANT_TURN_CHARS)
                    : truncateAtBoundary(turn.content(), MAX_USER_TURN_CHARS);
            condensedRecent.add(new ConversationTurn(turn.role(), condensed));
        }

        int recentBudget = olderTurns.isEmpty()
                ? MAX_TOTAL_HISTORY_CHARS
                : MAX_TOTAL_HISTORY_CHARS - MAX_SUMMARY_CHARS;

        int usedChars = 0;
        int keepFrom = condensedRecent.size();
        for (int i = condensedRecent.size() - 1; i >= 0; i--) {
            int turnLen = condensedRecent.get(i).content().length();
            if (usedChars + turnLen > recentBudget) {
                break;
            }
            usedChars += turnLen;
            keepFrom = i;
        }

        if (keepFrom == condensedRecent.size() && !condensedRecent.isEmpty()) {
            ConversationTurn newest = condensedRecent.get(condensedRecent.size() - 1);
            String fitted = "assistant".equals(newest.role())
                    ? condenseAssistantContent(newest.content(), recentBudget)
                    : truncateAtBoundary(newest.content(), recentBudget);
            condensedRecent.set(condensedRecent.size() - 1, new ConversationTurn(newest.role(), fitted));
            keepFrom = condensedRecent.size() - 1;
        }

        if (keepFrom > 0 && keepFrom + 1 < condensedRecent.size()
                && "assistant".equals(condensedRecent.get(keepFrom).role())) {
            keepFrom++;
        }

        if (keepFrom > 0) {
            olderTurns.addAll(condensedRecent.subList(0, keepFrom));
        }
        List<ConversationTurn> finalRecent = List.copyOf(condensedRecent.subList(keepFrom, condensedRecent.size()));
        String summary = summarizeOlderTurns(olderTurns, MAX_SUMMARY_CHARS);
        return new BoundedHistory(finalRecent, summary);
    }

    public List<RoleChatContentTurn> toChatContentTurns(
            List<ConversationTurn> recentTurns,
            String currentUserMessage) {
        int size = (recentTurns != null ? recentTurns.size() : 0) + 1;
        List<RoleChatContentTurn> turns = new ArrayList<>(size);
        if (recentTurns != null) {
            for (ConversationTurn turn : recentTurns) {
                turns.add(new RoleChatContentTurn(turn.role(), turn.content()));
            }
        }
        turns.add(new RoleChatContentTurn("user", currentUserMessage));
        return turns;
    }

    public static String stripVerifiedDataTags(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String withoutBlocks = VERIFIED_DATA_BLOCK_PATTERN.matcher(text).replaceAll("");
        return VERIFIED_DATA_TAG_REMNANT_PATTERN.matcher(withoutBlocks).replaceAll("");
    }

    public static String condenseAssistantContent(String content, int maxChars) {
        if (content == null) {
            return "";
        }
        String trimmed = content.trim();
        if (trimmed.length() <= maxChars) {
            return trimmed;
        }
        if (maxChars <= 40) {
            return truncateAtBoundary(trimmed, maxChars);
        }

        String[] rawLines = trimmed.split("\\R+");
        List<String> lines = new ArrayList<>(rawLines.length);
        for (String line : rawLines) {
            String clean = line.trim();
            if (!clean.isEmpty()) {
                lines.add(clean);
            }
        }
        if (lines.size() <= 1) {
            return truncateAtBoundary(trimmed, maxChars);
        }

        int reservedForMarker = CONDENSED_MARKER.length();
        int usableBudget = Math.max(80, maxChars - reservedForMarker);
        int openingBudget = Math.max(120, (int) (usableBudget * 0.55));
        int tailBudget = Math.max(80, (int) (usableBudget * 0.25));

        List<String> openingLines = new ArrayList<>();
        int openingUsed = 0;
        int idx = 0;
        while (idx < lines.size()) {
            String line = lines.get(idx);
            int addedLen = openingLines.isEmpty() ? line.length() : line.length() + 1;
            if (openingUsed + addedLen > openingBudget) {
                if (openingLines.isEmpty()) {
                    openingLines.add(truncateAtBoundary(line, openingBudget));
                    openingUsed = openingLines.get(0).length();
                    idx++;
                }
                break;
            }
            openingLines.add(line);
            openingUsed += addedLen;
            idx++;
        }

        List<String> tailLines = new ArrayList<>();
        int tailUsed = 0;
        int tailStart = lines.size();
        for (int i = lines.size() - 1; i >= idx && tailLines.size() < 2; i--) {
            String line = lines.get(i);
            int addedLen = tailLines.isEmpty() ? line.length() : line.length() + 1;
            if (tailUsed + addedLen > tailBudget) {
                break;
            }
            tailLines.add(0, line);
            tailUsed += addedLen;
            tailStart = i;
        }

        int middleBudget = usableBudget - openingUsed - tailUsed;
        List<String> middleHighlights = new ArrayList<>();
        int middleUsed = 0;
        for (int i = idx; i < tailStart && middleBudget > 40; i++) {
            String line = lines.get(i);
            if (!KEY_FACT_LINE_PATTERN.matcher(line).find()) {
                continue;
            }
            String candidate = line.length() > 180 ? truncateAtBoundary(line, 180) : line;
            int addedLen = middleHighlights.isEmpty() ? candidate.length() : candidate.length() + 1;
            if (middleUsed + addedLen > middleBudget) {
                break;
            }
            middleHighlights.add(candidate);
            middleUsed += addedLen;
        }

        boolean omittedLines = idx < tailStart && middleHighlights.size() < (tailStart - idx);
        StringBuilder out = new StringBuilder();
        out.append(String.join("\n", openingLines));
        if (omittedLines) {
            out.append(CONDENSED_MARKER);
        }
        if (!middleHighlights.isEmpty()) {
            out.append("\n").append(String.join("\n", middleHighlights));
        }
        if (!tailLines.isEmpty()) {
            out.append("\n").append(String.join("\n", tailLines));
        }
        String result = out.toString().trim();
        return result.length() <= maxChars ? result : truncateAtBoundary(result, maxChars);
    }

    public static String summarizeOlderTurns(List<ConversationTurn> olderTurns, int maxChars) {
        if (olderTurns == null || olderTurns.isEmpty() || maxChars <= 0) {
            return null;
        }
        List<String> entries = new ArrayList<>();
        int used = 0;
        for (int i = olderTurns.size() - 1; i >= 0; i--) {
            ConversationTurn turn = olderTurns.get(i);
            String prefix = "assistant".equals(turn.role()) ? "Assistant: " : "User: ";
            int snippetLimit = "assistant".equals(turn.role()) ? 220 : 150;
            String singleLine = turn.content().replaceAll("\\s+", " ").trim();
            String entry = prefix + truncateAtBoundary(singleLine, snippetLimit);
            int addedLen = entries.isEmpty() ? entry.length() : entry.length() + 1;
            if (used + addedLen > maxChars) {
                break;
            }
            entries.add(0, entry);
            used += addedLen;
        }
        return entries.isEmpty() ? null : String.join("\n", entries);
    }

    public static String truncateAtBoundary(String text, int maxChars) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.length() <= maxChars) {
            return trimmed;
        }
        if (maxChars <= 4) {
            return trimmed.substring(0, Math.max(0, maxChars));
        }
        int limit = maxChars - 3;
        int split = trimmed.lastIndexOf('\n', limit);
        if (split < limit / 2) {
            split = trimmed.lastIndexOf(' ', limit);
        }
        if (split < limit / 2) {
            split = limit;
        }
        return trimmed.substring(0, split).trim() + "...";
    }
}
