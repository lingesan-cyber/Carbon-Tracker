package com.carbon.carbondet.listener;

import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.service.AdminRecipientResolver;
import com.carbon.carbondet.service.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dispatches branded administrator email notifications asynchronously after transaction commit,
 * with bounded time-window deduplication so retries or error bursts never send duplicate emails.
 * Failures are caught and logged so business transactions are never rolled back.
 */
@Component
public class AdminEmailNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(AdminEmailNotificationListener.class);
    private static final Duration DEDUP_TTL = Duration.ofMinutes(30);
    private static final int MAX_DEDUP_ENTRIES = 5000;

    private final AdminRecipientResolver recipientResolver;
    private final EmailService emailService;
    private final TaskExecutor taskExecutor;
    private final Map<String, Instant> recentEventKeys = new ConcurrentHashMap<>();

    @Value("${carbon.email.async:true}")
    private boolean asyncEnabled;

    public AdminEmailNotificationListener(
            AdminRecipientResolver recipientResolver,
            @Autowired(required = false) EmailService emailService,
            @Autowired(required = false) @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.recipientResolver = recipientResolver;
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAdminEmailNotification(AdminEmailNotificationEvent event) {
        if (event == null || emailService == null) {
            return;
        }
        if (isDuplicate(event.dedupKey())) {
            log.debug("Suppressed duplicate admin email notification (type={}, dedupKey={})",
                    event.eventType(), event.dedupKey());
            return;
        }

        dispatch(event.eventType(), () -> {
            try {
                List<String> recipients = recipientResolver.resolveRecipients(event.preferenceCategory());
                if (recipients.isEmpty()) {
                    log.warn("No active/configured admin recipients found for eventType={}", event.eventType());
                    return;
                }
                for (String adminEmail : recipients) {
                    try {
                        boolean sent = emailService.sendAdminAlertEmail(
                                new EmailService.AdminAlertEmailData(
                                        adminEmail,
                                        event.eventType(),
                                        event.severity().name(),
                                        event.subject(),
                                        event.headline(),
                                        event.description(),
                                        event.details(),
                                        event.ctaLabel(),
                                        event.ctaPath(),
                                        event.noticeText(),
                                        event.occurredAt()
                                )
                        );
                        if (sent) {
                            log.info("Admin email delivered: type={}, recipient={}", event.eventType(), adminEmail);
                        } else {
                            log.warn("Admin email not delivered: type={}, recipient={}", event.eventType(), adminEmail);
                        }
                    } catch (Exception ex) {
                        log.error("Failed sending admin email type={} to {}: {}",
                                event.eventType(), adminEmail, ex.getMessage());
                    }
                }
            } catch (Exception ex) {
                log.error("Unexpected error dispatching admin email eventType={}: {}",
                        event.eventType(), ex.getMessage());
            }
        });
    }

    boolean isDuplicate(String dedupKey) {
        if (dedupKey == null || dedupKey.isBlank()) {
            return false;
        }
        Instant now = Instant.now();
        if (recentEventKeys.size() >= MAX_DEDUP_ENTRIES) {
            Instant cutoff = now.minus(DEDUP_TTL);
            recentEventKeys.entrySet().removeIf(e -> e.getValue().isBefore(cutoff));
            if (recentEventKeys.size() >= MAX_DEDUP_ENTRIES) {
                recentEventKeys.clear();
            }
        }
        Instant previous = recentEventKeys.putIfAbsent(dedupKey, now);
        if (previous != null) {
            if (previous.plus(DEDUP_TTL).isAfter(now)) {
                return true;
            }
            recentEventKeys.put(dedupKey, now);
        }
        return false;
    }

    private void dispatch(String eventType, Runnable task) {
        if (asyncEnabled && taskExecutor != null) {
            try {
                taskExecutor.execute(task);
                return;
            } catch (TaskRejectedException ex) {
                log.warn("Async executor rejected admin email task ({}); falling back to sync: {}",
                        eventType, ex.getMessage());
            }
        }
        task.run();
    }
}
