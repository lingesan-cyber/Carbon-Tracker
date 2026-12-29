package com.carbon.carbondet.listener;

import com.carbon.carbondet.event.ActivityLoggedEvent;
import com.carbon.carbondet.event.CarbonReductionMilestoneReachedEvent;
import com.carbon.carbondet.event.GoalAchievedEvent;
import com.carbon.carbondet.event.StreakMilestoneReachedEvent;
import com.carbon.carbondet.service.BadgeService;
import com.carbon.carbondet.service.NotificationService;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Dedicated event listener processing achievement milestones upon successful transaction commit.
 */
@Component
public class AchievementEventListener {

    private static final Logger log = LoggerFactory.getLogger(AchievementEventListener.class);

    private final BadgeService badgeService;
    private NotificationService notificationService;
    private UserRepository userRepository;

    public AchievementEventListener(BadgeService badgeService) {
        this.badgeService = badgeService;
    }

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setUserRepository(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onActivityLogged(ActivityLoggedEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        try {
            // Milestone A: 7-Day Activity Streak (award only when first reaching 7 days; avoid duplicate checks if already earned)
            int streak = badgeService.calculateUserCurrentStreak(event.userId());
            if (streak >= 3) {
                notifyStreakMilestone(event.userId(), streak >= 7 ? 7 : 3);
            }
            if (!badgeService.hasUserEarnedBadge(event.userId(), "Consistency Pro") && streak >= 7) {
                badgeService.checkAndAwardStreakMilestone(event.userId(), streak);
            }

            // Milestone C: Check cumulative verified reduction independently of goal completion
            BigDecimal verifiedReduction = badgeService.calculateVerifiedReductionKg(event.userId());
            if (verifiedReduction.compareTo(BigDecimal.valueOf(10)) >= 0) {
                badgeService.checkAndAwardCarbonReductionMilestones(event.userId(), verifiedReduction);
            }
        } catch (Exception ex) {
            log.error("Failed to process ActivityLoggedEvent for user {}: {}", event.userId(), ex.getMessage(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onStreakMilestoneReached(StreakMilestoneReachedEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        try {
            if (event.streakDays() >= 7 && !badgeService.hasUserEarnedBadge(event.userId(), "Consistency Pro")) {
                badgeService.checkAndAwardStreakMilestone(event.userId(), event.streakDays());
            }
            if (event.streakDays() >= 3) {
                notifyStreakMilestone(event.userId(), event.streakDays());
            }
        } catch (Exception ex) {
            log.error("Failed to process StreakMilestoneReachedEvent for user {}: {}", event.userId(), ex.getMessage(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onGoalAchieved(GoalAchievedEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        try {
            // Milestone B: First Goal Achieved
            badgeService.checkAndAwardGoalMilestone(event.userId());

            // Milestone C: Evaluate cumulative verified reduction upon goal achievement
            BigDecimal verifiedReduction = badgeService.calculateVerifiedReductionKg(event.userId());
            badgeService.checkAndAwardCarbonReductionMilestones(event.userId(), verifiedReduction);
        } catch (Exception ex) {
            log.error("Failed to process GoalAchievedEvent for user {}: {}", event.userId(), ex.getMessage(), ex);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCarbonReductionMilestoneReached(CarbonReductionMilestoneReachedEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        try {
            // Milestone C: Verified Cumulative Carbon Reduction (10, 25, 50 kg)
            badgeService.checkAndAwardCarbonReductionMilestones(event.userId(), event.cumulativeVerifiedReductionKg());
        } catch (Exception ex) {
            log.error("Failed to process CarbonReductionMilestoneReachedEvent for user {}: {}", event.userId(), ex.getMessage(), ex);
        }
    }

    private void notifyStreakMilestone(Long userId, int days) {
        if (notificationService == null || userRepository == null || days < 3) {
            return;
        }
        userRepository.findById(userId).ifPresent(user -> notificationService.notifyUser(
                user,
                null,
                "ACTIVITY",
                "STREAK_MILESTONE",
                days + "-Day Logging Streak!",
                "Great consistency! You reached a " + days + "-day activity logging streak.",
                "notificationsModule.events.streakMilestone",
                Map.of("days", days),
                "ACTIVITY",
                userId,
                "/badges",
                "streak_milestone_" + userId + "_" + days + "d"
        ));
    }
}
