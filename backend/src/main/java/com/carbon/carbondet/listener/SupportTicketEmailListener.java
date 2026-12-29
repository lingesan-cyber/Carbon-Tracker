package com.carbon.carbondet.listener;

import com.carbon.carbondet.event.SupportTicketAdminReplyEvent;
import com.carbon.carbondet.event.SupportTicketInProgressEvent;
import com.carbon.carbondet.event.SupportTicketSubmittedEvent;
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
 * Dispatches customer support ticket confirmation, status update (IN_PROGRESS),
 * and admin reply email notifications strictly after the database transaction commits.
 * Email failures are caught and logged so ticket operations are never rolled back.
 */
@Component
public class SupportTicketEmailListener {

    private static final Logger log = LoggerFactory.getLogger(SupportTicketEmailListener.class);

    private final EmailService emailService;
    private final TaskExecutor taskExecutor;

    @Value("${carbon.email.async:true}")
    private boolean asyncEnabled;

    public SupportTicketEmailListener(
            EmailService emailService,
            @Autowired(required = false) @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketSubmitted(SupportTicketSubmittedEvent event) {
        if (event == null || event.emailData() == null || emailService == null) {
            return;
        }
        dispatch(() -> {
            try {
                emailService.sendSupportTicketSubmittedEmail(event.emailData());
            } catch (Exception ex) {
                log.error("Unexpected error while dispatching support ticket confirmation email for {}: {}",
                        event.emailData().ticketNumber(), ex.getMessage());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTicketInProgress(SupportTicketInProgressEvent event) {
        if (event == null || event.emailData() == null || emailService == null) {
            return;
        }
        dispatch(() -> {
            try {
                emailService.sendSupportTicketInProgressEmail(event.emailData());
            } catch (Exception ex) {
                log.error("Unexpected error while dispatching support ticket IN_PROGRESS email for {}: {}",
                        event.emailData().ticketNumber(), ex.getMessage());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAdminReply(SupportTicketAdminReplyEvent event) {
        if (event == null || event.emailData() == null || emailService == null) {
            return;
        }
        dispatch(() -> {
            try {
                emailService.sendSupportTicketAdminReplyEmail(event.emailData());
            } catch (Exception ex) {
                log.error("Unexpected error while dispatching support admin reply email for {}: {}",
                        event.emailData().ticketNumber(), ex.getMessage());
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
