package com.carbon.carbondet.listener;

import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationDocument;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationDocumentType;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.OrganizationVerificationApprovedEvent;
import com.carbon.carbondet.event.OrganizationVerificationRejectedEvent;
import com.carbon.carbondet.event.OrganizationVerificationSubmittedEvent;
import com.carbon.carbondet.repository.OrganizationDocumentRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dispatches organization verification admin alerts and approval/rejection emails strictly
 * after the database transaction commits. Failures are logged and never roll back DB changes.
 */
@Component
public class OrganizationVerificationEmailListener {

    private static final Logger log = LoggerFactory.getLogger(OrganizationVerificationEmailListener.class);

    private final OrganizationRepository organizationRepository;
    private final OrganizationDocumentRepository documentRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final TaskExecutor taskExecutor;

    @Value("${carbon.email.async:true}")
    private boolean asyncEnabled;

    @Value("${carbon.admin.email:}")
    private String configuredAdminEmail;

    @Value("${carbon.admin.notification-emails:}")
    private String configuredNotificationEmails;

    public OrganizationVerificationEmailListener(
            OrganizationRepository organizationRepository,
            OrganizationDocumentRepository documentRepository,
            UserRepository userRepository,
            @Autowired(required = false) EmailService emailService,
            @Autowired(required = false) @Qualifier("applicationTaskExecutor") TaskExecutor taskExecutor) {
        this.organizationRepository = organizationRepository;
        this.documentRepository = documentRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.taskExecutor = taskExecutor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationVerificationSubmitted(OrganizationVerificationSubmittedEvent event) {
        if (event == null || event.organizationId() == null) {
            return;
        }
        Long orgId = event.organizationId();
        String notificationType = "ADMIN_ORG_VERIFICATION_REQUEST";
        if (emailService == null) {
            log.warn("EmailService bean unavailable; skipping {} notification for orgId={}", notificationType, orgId);
            return;
        }
        log.info("Listener invoked after commit for orgId={} (notificationType={})", orgId, notificationType);
        dispatch(orgId, notificationType, () -> {
            try {
                Organization org = organizationRepository.findById(orgId).orElse(null);
                if (org == null) {
                    log.warn("Organization not found during {} email dispatch (orgId={})", notificationType, orgId);
                    return;
                }
                List<OrganizationDocument> docs = documentRepository.findAllByOrganizationIdOrderByUploadedAtAscIdAsc(org.getId());
                int docCount = docs.size();
                String docSummary = buildDocumentSummary(docs);
                List<String> adminEmails = resolveAdminRecipientEmails();
                log.info("Resolved {} admin recipient(s) for {} (orgId={}): {}",
                        adminEmails.size(), notificationType, org.getId(), adminEmails);
                if (adminEmails.isEmpty()) {
                    log.warn("No configured or active system admin emails found for {} (orgId={})",
                            notificationType, org.getId());
                    return;
                }

                String orgName = (org.getOrganizationName() != null && !org.getOrganizationName().isBlank())
                        ? org.getOrganizationName().trim()
                        : org.getLegalOrganizationName();
                String legalName = (org.getLegalOrganizationName() != null && !org.getLegalOrganizationName().isBlank())
                        ? org.getLegalOrganizationName().trim()
                        : orgName;
                String fullAddress = formatFullAddress(org);

                for (String adminEmail : adminEmails) {
                    try {
                        log.info("Starting {} email delivery to admin={} for orgId={}",
                                notificationType, adminEmail, org.getId());
                        boolean sent = emailService.sendAdminOrganizationVerificationRequestEmail(
                                new EmailService.AdminOrganizationVerificationRequestEmailData(
                                        adminEmail,
                                        org.getId(),
                                        orgName,
                                        legalName,
                                        org.getEmail(),
                                        org.getOrganizationType(),
                                        org.getIndustry(),
                                        org.getRegistrationNumber(),
                                        org.getTaxId(),
                                        org.getContactPersonName(),
                                        org.getContactPersonDesignation(),
                                        org.getContactPhone(),
                                        fullAddress,
                                        org.getOrganizationSize(),
                                        org.getSubmittedAt() != null ? org.getSubmittedAt() : org.getCreatedAt(),
                                        docCount,
                                        docSummary
                                )
                        );
                        if (sent) {
                            log.info("Completed {} email delivery to admin={} for orgId={}",
                                    notificationType, adminEmail, org.getId());
                        } else {
                            log.error("{} email delivery returned false for admin={} orgId={}",
                                    notificationType, adminEmail, org.getId());
                        }
                    } catch (Exception ex) {
                        log.error("Failed sending {} notification to admin={} for orgId={}: {}",
                                notificationType, adminEmail, org.getId(), ex.getMessage(), ex);
                    }
                }
            } catch (Exception ex) {
                log.error("Unexpected error dispatching {} for orgId={}: {}",
                        notificationType, orgId, ex.getMessage(), ex);
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationVerificationApproved(OrganizationVerificationApprovedEvent event) {
        if (event == null || event.organizationId() == null) {
            return;
        }
        Long orgId = event.organizationId();
        String notificationType = "ORG_VERIFICATION_APPROVED";
        if (emailService == null) {
            log.warn("EmailService bean unavailable; skipping {} notification for orgId={}", notificationType, orgId);
            return;
        }
        log.info("Listener invoked after commit for orgId={} (notificationType={})", orgId, notificationType);
        dispatch(orgId, notificationType, () -> {
            try {
                Organization org = organizationRepository.findById(orgId).orElse(null);
                if (org == null) {
                    log.warn("Organization not found during {} email dispatch (orgId={})", notificationType, orgId);
                    return;
                }
                String recipientEmail = resolveOrganizationRecipientEmail(org);
                log.info("Resolved organization recipient={} for {} (orgId={})",
                        recipientEmail, notificationType, org.getId());
                if (recipientEmail == null) {
                    log.warn("Organization recipient email is missing for {} (orgId={})", notificationType, org.getId());
                    return;
                }
                log.info("Starting {} email delivery to recipient={} for orgId={}",
                        notificationType, recipientEmail, org.getId());
                boolean sent = emailService.sendOrganizationApprovedEmail(
                        new EmailService.OrganizationVerificationDecisionEmailData(
                                org.getId(),
                                recipientEmail,
                                org.getOrganizationName(),
                                null,
                                org.getPreferredLanguage()
                        )
                );
                if (sent) {
                    log.info("Completed {} email delivery to recipient={} for orgId={}",
                            notificationType, recipientEmail, org.getId());
                } else {
                    log.error("{} email delivery returned false for recipient={} orgId={}",
                            notificationType, recipientEmail, org.getId());
                }
            } catch (Exception ex) {
                log.error("Failed dispatching {} email for orgId={}: {}",
                        notificationType, orgId, ex.getMessage(), ex);
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onOrganizationVerificationRejected(OrganizationVerificationRejectedEvent event) {
        if (event == null || event.organizationId() == null) {
            return;
        }
        Long orgId = event.organizationId();
        String notificationType = "ORG_VERIFICATION_REJECTED";
        if (emailService == null) {
            log.warn("EmailService bean unavailable; skipping {} notification for orgId={}", notificationType, orgId);
            return;
        }
        log.info("Listener invoked after commit for orgId={} (notificationType={})", orgId, notificationType);
        dispatch(orgId, notificationType, () -> {
            try {
                Organization org = organizationRepository.findById(orgId).orElse(null);
                if (org == null) {
                    log.warn("Organization not found during {} email dispatch (orgId={})", notificationType, orgId);
                    return;
                }
                String recipientEmail = resolveOrganizationRecipientEmail(org);
                log.info("Resolved organization recipient={} for {} (orgId={})",
                        recipientEmail, notificationType, org.getId());
                if (recipientEmail == null) {
                    log.warn("Organization recipient email is missing for {} (orgId={})", notificationType, org.getId());
                    return;
                }
                log.info("Starting {} email delivery to recipient={} for orgId={}",
                        notificationType, recipientEmail, org.getId());
                boolean sent = emailService.sendOrganizationRejectedEmail(
                        new EmailService.OrganizationVerificationDecisionEmailData(
                                org.getId(),
                                recipientEmail,
                                org.getOrganizationName(),
                                event.rejectionReason() != null ? event.rejectionReason() : org.getRejectionReason(),
                                org.getPreferredLanguage()
                        )
                );
                if (sent) {
                    log.info("Completed {} email delivery to recipient={} for orgId={}",
                            notificationType, recipientEmail, org.getId());
                } else {
                    log.error("{} email delivery returned false for recipient={} orgId={}",
                            notificationType, recipientEmail, org.getId());
                }
            } catch (Exception ex) {
                log.error("Failed dispatching {} email for orgId={}: {}",
                        notificationType, orgId, ex.getMessage(), ex);
            }
        });
    }

    private String resolveOrganizationRecipientEmail(Organization org) {
        if (org.getEmail() != null && !org.getEmail().isBlank()) {
            return org.getEmail().trim().toLowerCase(Locale.ROOT);
        }
        if (org.getContactEmail() != null && !org.getContactEmail().isBlank()) {
            return org.getContactEmail().trim().toLowerCase(Locale.ROOT);
        }
        return null;
    }

    private String buildDocumentSummary(List<OrganizationDocument> docs) {
        if (docs == null || docs.isEmpty()) {
            return "0 documents";
        }
        Map<OrganizationDocumentType, Integer> counts = new EnumMap<>(OrganizationDocumentType.class);
        for (OrganizationDocument doc : docs) {
            if (doc.getDocumentType() != null) {
                counts.merge(doc.getDocumentType(), 1, Integer::sum);
            }
        }
        List<String> labels = new ArrayList<>();
        appendDocCount(labels, counts, OrganizationDocumentType.REGISTRATION_CERTIFICATE, "Registration Certificate");
        appendDocCount(labels, counts, OrganizationDocumentType.TAX_DOCUMENT, "GST / Tax Document");
        appendDocCount(labels, counts, OrganizationDocumentType.ADDRESS_PROOF, "Address Proof");
        appendDocCount(labels, counts, OrganizationDocumentType.SUPPORTING_DOCUMENT, "Supporting Document");
        return docs.size() + " document(s)" + (labels.isEmpty() ? "" : " (" + String.join(", ", labels) + ")");
    }

    private void appendDocCount(
            List<String> labels,
            Map<OrganizationDocumentType, Integer> counts,
            OrganizationDocumentType type,
            String label) {
        Integer count = counts.get(type);
        if (count != null && count > 0) {
            labels.add(label + ": " + count);
        }
    }

    private List<String> resolveAdminRecipientEmails() {
        Set<String> recipients = new LinkedHashSet<>();
        Set<String> optedOutAdminEmails = new java.util.HashSet<>();
        List<User> activeAdmins = userRepository.findByRoleAndActiveTrue(Role.ADMIN);
        for (User admin : activeAdmins) {
            if (admin.getEmail() != null && !admin.getEmail().isBlank()) {
                String normalized = admin.getEmail().trim().toLowerCase(Locale.ROOT);
                if (admin.isAdminEmailNotifications() && admin.isAdminOrgVerificationNotifications()) {
                    recipients.add(normalized);
                } else {
                    optedOutAdminEmails.add(normalized);
                }
            }
        }
        if (configuredNotificationEmails != null && !configuredNotificationEmails.isBlank()) {
            for (String raw : configuredNotificationEmails.split(",")) {
                String trimmed = raw.trim().toLowerCase(Locale.ROOT);
                if (!trimmed.isEmpty() && !optedOutAdminEmails.contains(trimmed)) {
                    recipients.add(trimmed);
                }
            }
        }
        if (configuredAdminEmail != null && !configuredAdminEmail.isBlank()) {
            String trimmed = configuredAdminEmail.trim().toLowerCase(Locale.ROOT);
            if (!optedOutAdminEmails.contains(trimmed)) {
                recipients.add(trimmed);
            }
        }
        return new ArrayList<>(recipients);
    }

    private String formatFullAddress(Organization org) {
        List<String> parts = new ArrayList<>();
        if (org.getAddress() != null && !org.getAddress().isBlank()) {
            parts.add(org.getAddress().trim());
        }
        if (org.getCity() != null && !org.getCity().isBlank()) {
            parts.add(org.getCity().trim());
        }
        if (org.getStateProvince() != null && !org.getStateProvince().isBlank()) {
            parts.add(org.getStateProvince().trim());
        }
        if (org.getPostalCode() != null && !org.getPostalCode().isBlank()) {
            parts.add(org.getPostalCode().trim());
        }
        if (org.getCountry() != null && !org.getCountry().isBlank()) {
            parts.add(org.getCountry().trim());
        }
        return parts.isEmpty() ? "-" : String.join(", ", parts);
    }

    private void dispatch(Long orgId, String notificationType, Runnable task) {
        if (asyncEnabled && taskExecutor != null) {
            try {
                taskExecutor.execute(task);
                return;
            } catch (TaskRejectedException ex) {
                log.warn("Async executor rejected {} task for orgId={}; falling back to synchronous execution: {}",
                        notificationType, orgId, ex.getMessage());
            }
        }
        task.run();
    }
}
