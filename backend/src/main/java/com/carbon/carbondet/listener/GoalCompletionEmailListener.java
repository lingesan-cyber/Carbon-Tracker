package com.carbon.carbondet.listener;

import com.carbon.carbondet.event.GoalAchievedEvent;
import com.carbon.carbondet.service.GoalCompletionEmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Triggers congratulatory goal completion emails only after the goal-completion DB transaction commits.
 */
@Component
public class GoalCompletionEmailListener {

    private static final Logger log = LoggerFactory.getLogger(GoalCompletionEmailListener.class);

    private final GoalCompletionEmailService goalCompletionEmailService;
    private final TaskExecutor taskExecutor;

    @Value("${carbon.email.async:true}")
    private boolean asyncEnabled;

    public GoalCompletionEmailListener(
            GoalCompletionEmailService goalCompletionEmailService,
            @Autowired(required = false) @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.goalCompletionEmailService = goalCompletionEmailService;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onGoalAchieved(GoalAchievedEvent event) {
        if (event == null || event.goalId() == null) {
            return;
        }
        Runnable task = () -> {
            try {
                goalCompletionEmailService.handleGoalAchieved(event.goalId(), event.achievedReductionKg());
            } catch (Exception ex) {
                log.error("Failed to dispatch goal completion email for goal {}: {}", event.goalId(), ex.getMessage());
            }
        };

        if (asyncEnabled && taskExecutor != null) {
            taskExecutor.execute(task);
        } else {
            task.run();
        }
    }
}
