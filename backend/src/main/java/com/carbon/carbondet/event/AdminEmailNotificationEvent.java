package com.carbon.carbondet.event;

import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generic post-commit event for administrator email notifications across
 * Users, Organizations, Support Center, Employees, and Critical Platform Events.
 * Never store passwords, OTPs, tokens, or sensitive credentials in {@code details}.
 */
public record AdminEmailNotificationEvent(
        String eventType,
        String preferenceCategory,
        Severity severity,
        String dedupKey,
        String subject,
        String headline,
        String description,
        Map<String, String> details,
        String ctaLabel,
        String ctaPath,
        String noticeText,
        OffsetDateTime occurredAt
) {
    public enum Severity {
        INFO,
        SUCCESS,
        WARNING,
        CRITICAL
    }

    public AdminEmailNotificationEvent {
        details = details == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(details));
        severity = severity == null ? Severity.INFO : severity;
        occurredAt = occurredAt == null ? OffsetDateTime.now() : occurredAt;
    }
}
