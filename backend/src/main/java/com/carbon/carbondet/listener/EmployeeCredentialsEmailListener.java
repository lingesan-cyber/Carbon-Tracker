package com.carbon.carbondet.listener;

import com.carbon.carbondet.event.EmployeeCredentialsDispatchEvent;
import com.carbon.carbondet.service.EmailService;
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
 * Dispatches employee welcome/resend credential emails strictly after the DB transaction commits.
 * Runs asynchronously in production and synchronously when carbon.email.async=false in tests.
 */
@Component
public class EmployeeCredentialsEmailListener {

    private static final Logger log = LoggerFactory.getLogger(EmployeeCredentialsEmailListener.class);

    private final EmailService emailService;
    private final TaskExecutor taskExecutor;

    @Value("${carbon.email.async:true}")
    private boolean asyncEnabled;

    public EmployeeCredentialsEmailListener(
            EmailService emailService,
            @Autowired(required = false) @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onEmployeeCredentialsDispatch(EmployeeCredentialsDispatchEvent event) {
        if (event == null || event.emailData() == null) {
            return;
        }
        Runnable task = () -> {
            try {
                emailService.sendEmployeeCredentialsEmail(event.emailData());
            } catch (Exception ex) {
                log.error("Unexpected error while dispatching employee credential email to {}: {}",
                        event.emailData().recipientEmail(), ex.getMessage());
            }
        };

        if (asyncEnabled && taskExecutor != null) {
            taskExecutor.execute(task);
        } else {
            task.run();
        }
    }
}
