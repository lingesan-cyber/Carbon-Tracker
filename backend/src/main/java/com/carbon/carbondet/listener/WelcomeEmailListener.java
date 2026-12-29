package com.carbon.carbondet.listener;

import com.carbon.carbondet.event.OrganizationFirstLoginEvent;
import com.carbon.carbondet.event.UserFirstLoginEvent;
import com.carbon.carbondet.service.WelcomeEmailService;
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
 * Dispatches first-login Welcome Emails asynchronously after transaction commit
 * (or synchronously when carbon.email.async=false in tests).
 */
@Component
public class WelcomeEmailListener {

    private static final Logger log = LoggerFactory.getLogger(WelcomeEmailListener.class);

    private final WelcomeEmailService welcomeEmailService;
    private final TaskExecutor taskExecutor;

    @Value("${carbon.email.async:true}")
    private boolean asyncEnabled;

    public WelcomeEmailListener(
            WelcomeEmailService welcomeEmailService,
            @Autowired(required = false) @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.welcomeEmailService = welcomeEmailService;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserFirstLogin(UserFirstLoginEvent event) {
        if (event == null || event.userId() == null) {
            return;
        }
        dispatch(() -> {
            try {
                welcomeEmailService.handleUserFirstLogin(event.userId());
            } catch (Exception ex) {
                log.warn("Failed to process welcome email for user {}: {}", event.userId(), ex.getMessage());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationFirstLogin(OrganizationFirstLoginEvent event) {
        if (event == null || event.organizationId() == null) {
            return;
        }
        dispatch(() -> {
            try {
                welcomeEmailService.handleOrganizationFirstLogin(event.organizationId());
            } catch (Exception ex) {
                log.warn("Failed to process welcome email for organization {}: {}", event.organizationId(), ex.getMessage());
            }
        });
    }

    private void dispatch(Runnable task) {
        if (asyncEnabled && taskExecutor != null) {
            taskExecutor.execute(task);
        } else {
            task.run();
        }
    }
}
