package com.carbon.carbondet.service;

import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.repository.GoalRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Sends a single congratulatory email per completed goal, enforces user notification preferences,
 * prevents concurrent/duplicate sends via an atomic PostgreSQL state claim, and safely retries failures.
 */
@Service
public class GoalCompletionEmailService {

    private static final Logger log = LoggerFactory.getLogger(GoalCompletionEmailService.class);

    private final GoalRepository goalRepository;
    private final EmailService emailService;
    private final TransactionTemplate requiresNewTx;

    @Autowired
    public GoalCompletionEmailService(
            GoalRepository goalRepository,
            EmailService emailService,
            @Autowired(required = false) PlatformTransactionManager transactionManager) {
        this.goalRepository = goalRepository;
        this.emailService = emailService;
        if (transactionManager != null) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.requiresNewTx = template;
        } else {
            this.requiresNewTx = null;
        }
    }

    public void handleGoalAchieved(Long goalId, BigDecimal eventReductionKg) {
        if (goalId == null) {
            return;
        }

        EmailService.GoalCompletionEmailData payload = runInRequiresNewTx(() -> claimAndBuildPayload(goalId, eventReductionKg));
        if (payload == null) {
            return;
        }

        try {
            EmailService.EmailSendOutcome outcome = emailService.sendGoalCompletionEmailWithOutcome(payload);
            if (outcome == EmailService.EmailSendOutcome.DELIVERED) {
                runInRequiresNewTxVoid(() ->
                        goalRepository.updateCompletionEmailResult(goalId, "SENT", OffsetDateTime.now(), null));
            } else if (outcome == EmailService.EmailSendOutcome.UNCERTAIN_DELIVERY) {
                runInRequiresNewTxVoid(() ->
                        goalRepository.updateCompletionEmailResult(
                                goalId,
                                "FAILED",
                                null,
                                "UNCERTAIN: SMTP acknowledgement timeout or dropped connection; automatic retry suppressed to prevent duplicate delivery"));
            } else {
                runInRequiresNewTxVoid(() ->
                        goalRepository.updateCompletionEmailResult(
                                goalId, "FAILED", null, "SMTP delivery failed before acceptance or mail sender unavailable"));
            }
        } catch (Exception ex) {
            boolean uncertain = emailService != null
                    && emailService.classifyDeliveryFailure(ex) == EmailService.EmailSendOutcome.UNCERTAIN_DELIVERY;
            log.warn("Error while sending goal completion email for goal {} (uncertain={}): {}",
                    goalId, uncertain, ex.getMessage());
            String errorMsg = uncertain
                    ? "UNCERTAIN: " + (ex.getMessage() != null ? ex.getMessage() : "Uncertain SMTP delivery outcome")
                    : (ex.getMessage() != null ? ex.getMessage() : "Email delivery error");
            runInRequiresNewTxVoid(() ->
                    goalRepository.updateCompletionEmailResult(
                            goalId,
                            "FAILED",
                            null,
                            errorMsg));
        }
    }

    @Scheduled(fixedDelayString = "${carbon.email.retry-delay-ms:300000}")
    public void retryFailedGoalCompletionEmails() {
        List<Goal> failedGoals = goalRepository.findRetryableFailedCompletionEmails();
        for (Goal goal : failedGoals) {
            try {
                handleGoalAchieved(goal.getId(), null);
            } catch (Exception ex) {
                log.warn("Retry attempt failed for goal {}: {}", goal.getId(), ex.getMessage());
            }
        }
    }

    protected EmailService.GoalCompletionEmailData claimAndBuildPayload(Long goalId, BigDecimal eventReductionKg) {
        Goal goal = goalRepository.findWithUserById(goalId).orElse(null);
        if (goal == null || goal.getUser() == null || goal.getStatus() != GoalStatus.COMPLETED) {
            return null;
        }

        User user = goal.getUser();
        if (!user.isEmailGoalNotifications()) {
            if ("NONE".equals(goal.getCompletionEmailStatus()) || "FAILED".equals(goal.getCompletionEmailStatus())) {
                goalRepository.updateCompletionEmailResult(goalId, "SKIPPED_OPT_OUT", null, null);
            }
            return null;
        }

        int claimed = goalRepository.claimCompletionEmailSend(goalId);
        if (claimed == 0) {
            log.debug("Skipping duplicate or already-handled completion email for goal {}", goalId);
            return null;
        }

        return buildEmailData(goal, user, eventReductionKg);
    }

    private <T> T runInRequiresNewTx(java.util.function.Supplier<T> action) {
        if (requiresNewTx != null) {
            return requiresNewTx.execute(status -> action.get());
        }
        return action.get();
    }

    private void runInRequiresNewTxVoid(Runnable action) {
        if (requiresNewTx != null) {
            requiresNewTx.executeWithoutResult(status -> action.run());
        } else {
            action.run();
        }
    }

    private EmailService.GoalCompletionEmailData buildEmailData(
            Goal goal,
            User user,
            BigDecimal eventReductionKg) {
        BigDecimal targetReductionKg = null;
        if (goal.getBaselineEmissions() != null && goal.getTargetEmissions() != null) {
            targetReductionKg = goal.getBaselineEmissions().subtract(goal.getTargetEmissions()).max(BigDecimal.ZERO);
        }

        BigDecimal achievedReductionKg = eventReductionKg;
        if ((achievedReductionKg == null || achievedReductionKg.compareTo(BigDecimal.ZERO) == 0)
                && goal.getBaselineEmissions() != null
                && goal.getCurrentEmissions() != null
                && Boolean.TRUE.equals(goal.getHasActivityData())) {
            achievedReductionKg = goal.getBaselineEmissions().subtract(goal.getCurrentEmissions()).max(BigDecimal.ZERO);
        }
        if (achievedReductionKg != null && !Boolean.TRUE.equals(goal.getHasActivityData())
                && achievedReductionKg.compareTo(BigDecimal.ZERO) == 0) {
            achievedReductionKg = null;
        }

        BigDecimal completionPercentage = null;
        if (targetReductionKg != null && targetReductionKg.compareTo(BigDecimal.ZERO) > 0 && achievedReductionKg != null) {
            completionPercentage = achievedReductionKg
                    .multiply(BigDecimal.valueOf(100))
                    .divide(targetReductionKg, 1, RoundingMode.HALF_UP)
                    .min(BigDecimal.valueOf(100));
        } else if (goal.getCurrentReductionPercentage() != null
                && goal.getCurrentReductionPercentage().compareTo(BigDecimal.ZERO) > 0) {
            completionPercentage = BigDecimal.valueOf(100);
        } else if (goal.getStatus() == GoalStatus.COMPLETED) {
            completionPercentage = BigDecimal.valueOf(100);
        }

        LocalDate completedDate = goal.getCompletedAt() != null
                ? goal.getCompletedAt().toLocalDate()
                : LocalDate.now();

        return new EmailService.GoalCompletionEmailData(
                user.getEmail(),
                user.getName(),
                goal.getTitle(),
                goal.getDescription(),
                targetReductionKg,
                achievedReductionKg,
                goal.getTargetReductionPercentage(),
                completionPercentage,
                goal.getStartDate(),
                completedDate,
                user.getPreferredLanguage()
        );
    }
}
