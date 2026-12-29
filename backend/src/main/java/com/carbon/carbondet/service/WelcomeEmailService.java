package com.carbon.carbondet.service;

import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;

/**
 * Coordinates single-delivery, concurrency-safe Welcome Emails upon a newly created user's
 * or organization's first completed sign-in.
 */
@Service
public class WelcomeEmailService {

    private static final Logger log = LoggerFactory.getLogger(WelcomeEmailService.class);

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final EmailService emailService;
    private final TransactionTemplate requiresNewTx;

    @Autowired
    public WelcomeEmailService(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            EmailService emailService,
            @Autowired(required = false) PlatformTransactionManager transactionManager) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.emailService = emailService;
        if (transactionManager != null) {
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            this.requiresNewTx = template;
        } else {
            this.requiresNewTx = null;
        }
    }

    public void handleUserFirstLogin(Long userId) {
        if (userId == null) {
            return;
        }
        EmailService.WelcomeEmailData payload = runInRequiresNewTx(() -> claimAndBuildUserPayload(userId));
        if (payload == null) {
            return;
        }

        try {
            boolean sent = emailService.sendWelcomeEmail(payload);
            if (sent) {
                runInRequiresNewTxVoid(() ->
                        userRepository.updateWelcomeEmailResult(userId, "SENT", OffsetDateTime.now()));
            } else {
                runInRequiresNewTxVoid(() ->
                        userRepository.updateWelcomeEmailResult(userId, "FAILED", null));
            }
        } catch (Exception ex) {
            log.warn("Error delivering welcome email for user {}: {}", userId, ex.getMessage());
            runInRequiresNewTxVoid(() ->
                    userRepository.updateWelcomeEmailResult(userId, "FAILED", null));
        }
    }

    public void handleOrganizationFirstLogin(Long organizationId) {
        if (organizationId == null) {
            return;
        }
        EmailService.WelcomeEmailData payload = runInRequiresNewTx(() -> claimAndBuildOrgPayload(organizationId));
        if (payload == null) {
            return;
        }

        try {
            boolean sent = emailService.sendWelcomeEmail(payload);
            if (sent) {
                runInRequiresNewTxVoid(() ->
                        organizationRepository.updateWelcomeEmailResult(organizationId, "SENT", OffsetDateTime.now()));
            } else {
                runInRequiresNewTxVoid(() ->
                        organizationRepository.updateWelcomeEmailResult(organizationId, "FAILED", null));
            }
        } catch (Exception ex) {
            log.warn("Error delivering welcome email for organization {}: {}", organizationId, ex.getMessage());
            runInRequiresNewTxVoid(() ->
                    organizationRepository.updateWelcomeEmailResult(organizationId, "FAILED", null));
        }
    }

    protected EmailService.WelcomeEmailData claimAndBuildUserPayload(Long userId) {
        int claimed = userRepository.claimWelcomeEmailSend(userId);
        if (claimed == 0) {
            return null;
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null || !user.isActive() || user.getEmail() == null || user.getEmail().isBlank()) {
            return null;
        }
        String accountType = user.getRole() == Role.ADMIN ? "ADMIN" : "USER";
        return new EmailService.WelcomeEmailData(
                user.getEmail(),
                user.getName(),
                accountType,
                user.getPreferredLanguage()
        );
    }

    protected EmailService.WelcomeEmailData claimAndBuildOrgPayload(Long organizationId) {
        int claimed = organizationRepository.claimWelcomeEmailSend(organizationId);
        if (claimed == 0) {
            return null;
        }
        Organization org = organizationRepository.findById(organizationId).orElse(null);
        if (org == null || org.getStatus() != OrganizationStatus.ACTIVE
                || org.getEmail() == null || org.getEmail().isBlank()) {
            return null;
        }
        return new EmailService.WelcomeEmailData(
                org.getEmail(),
                org.getOrganizationName(),
                "ORGANIZATION",
                "en"
        );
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
}
