package com.carbon.carbondet.service;

import jakarta.annotation.PostConstruct;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import javax.net.ssl.SSLHandshakeException;
import java.io.EOFException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.BindException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.PortUnreachableException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final int MAX_SMTP_ATTEMPTS = 2;

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String fromAddress;

    @Value("${carbon.app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    public EmailService(@Autowired(required = false) JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @PostConstruct
    void logMailConfigurationStatus() {
        if (mailSender == null) {
            log.warn("SMTP configuration check: JavaMailSender bean is not available.");
            return;
        }
        if (mailSender instanceof JavaMailSenderImpl impl) {
            boolean hasHost = hasText(impl.getHost());
            boolean hasUsername = hasText(impl.getUsername()) || hasText(fromAddress);
            boolean hasPassword = hasText(impl.getPassword());
            log.info("SMTP configuration check: host={}, port={}, usernameConfigured={}, passwordConfigured={}, frontendUrl={}",
                    safeText(impl.getHost(), "<missing>"),
                    impl.getPort(),
                    hasUsername,
                    hasPassword,
                    normalizedBaseUrl());
            if (!hasHost) {
                log.warn("SMTP host is missing (spring.mail.host).");
            }
            if (!hasUsername) {
                log.warn("SMTP username is missing (configure MAIL_USERNAME or spring.mail.username).");
            }
            if (!hasPassword) {
                log.warn("SMTP password is missing (configure MAIL_PASSWORD or spring.mail.password).");
            }
        } else {
            log.info("SMTP configuration check: custom/mock JavaMailSender bean active (fromConfigured={}, frontendUrl={})",
                    hasText(fromAddress), normalizedBaseUrl());
        }
    }

    public enum EmailSendOutcome {
        DELIVERED,
        FAILED_PRE_ACCEPTANCE,
        UNCERTAIN_DELIVERY
    }

    public record EmployeeCredentialEmailData(
            String recipientEmail,
            String employeeName,
            String employeeCode,
            String organizationName,
            String department,
            String jobTitle,
            String temporaryPassword,
            String languageCode,
            boolean isResend
    ) {}

    public record GoalCompletionEmailData(
            String recipientEmail,
            String userName,
            String goalTitle,
            String goalDescription,
            BigDecimal targetReductionKg,
            BigDecimal achievedReductionKg,
            BigDecimal targetReductionPercentage,
            BigDecimal completionPercentage,
            LocalDate startDate,
            LocalDate completionDate,
            String languageCode
    ) {}

    public record SupportTicketSubmittedEmailData(
            String recipientEmail,
            String recipientName,
            String ticketNumber,
            String subject,
            String categoryDisplayName,
            OffsetDateTime submittedAt,
            String languageCode
    ) {}

    public record SupportTicketInProgressEmailData(
            String recipientEmail,
            String recipientName,
            String ticketNumber,
            String subject,
            OffsetDateTime updatedAt,
            String languageCode
    ) {}

    public record SupportTicketAdminReplyEmailData(
            String recipientEmail,
            String recipientName,
            String ticketNumber,
            String subject,
            String adminMessage,
            OffsetDateTime repliedAt,
            String languageCode
    ) {}

    public record WelcomeEmailData(
            String recipientEmail,
            String recipientName,
            String accountType,
            String languageCode
    ) {}

    public record AdminOrganizationVerificationRequestEmailData(
            String adminRecipientEmail,
            Long organizationId,
            String organizationName,
            String legalOrganizationName,
            String organizationEmail,
            String organizationType,
            String industry,
            String registrationNumber,
            String taxId,
            String contactPersonName,
            String contactPersonDesignation,
            String mobileNumber,
            String organizationAddress,
            String employeeSize,
            OffsetDateTime submittedAt,
            int documentCount,
            String submittedDocumentSummary
    ) {
        public AdminOrganizationVerificationRequestEmailData(
                String adminRecipientEmail,
                Long organizationId,
                String organizationName,
                String organizationEmail,
                String organizationType,
                String industry,
                String registrationNumber,
                String taxId,
                String contactPersonName,
                String contactPersonDesignation,
                String mobileNumber,
                String organizationAddress,
                String employeeSize,
                OffsetDateTime submittedAt,
                int documentCount
        ) {
            this(adminRecipientEmail, organizationId, organizationName, organizationName, organizationEmail,
                    organizationType, industry, registrationNumber, taxId, contactPersonName,
                    contactPersonDesignation, mobileNumber, organizationAddress, employeeSize,
                    submittedAt, documentCount, null);
        }
    }

    public record OrganizationVerificationDecisionEmailData(
            Long organizationId,
            String recipientEmail,
            String organizationName,
            String rejectionReason,
            String languageCode
    ) {
        public OrganizationVerificationDecisionEmailData(
                String recipientEmail,
                String organizationName,
                String rejectionReason,
                String languageCode
        ) {
            this(null, recipientEmail, organizationName, rejectionReason, languageCode);
        }
    }

    public record AdminAlertEmailData(
            String adminRecipientEmail,
            String eventType,
            String severity,
            String subject,
            String headline,
            String description,
            Map<String, String> details,
            String ctaLabel,
            String ctaPath,
            String noticeText,
            OffsetDateTime occurredAt
    ) {}

    /**
     * Sends a responsive, Carbon Tracker branded HTML + plain-text notification email
     * to a system administrator for important platform events.
     * Never exposes passwords, tokens, OTPs, or secrets.
     */
    public boolean sendAdminAlertEmail(AdminAlertEmailData data) {
        if (data == null || !hasText(data.adminRecipientEmail())) {
            log.warn("Skipping admin alert email: missing recipient (eventType={})",
                    data != null ? data.eventType() : null);
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("SMTP is not configured. Skipping admin alert email (eventType={}, recipient={})",
                    data.eventType(), data.adminRecipientEmail());
            return false;
        }

        String recipient = data.adminRecipientEmail().trim();
        String eventType = safeText(data.eventType(), "ADMIN_ALERT");
        String severity = safeText(data.severity(), "INFO").toUpperCase(Locale.ROOT);
        String subject = safeText(data.subject(), "Carbon Tracker Admin Alert");
        String headline = safeText(data.headline(), subject);
        String description = safeText(data.description(), "An important event occurred on the Carbon Tracker platform.");
        String occurredText = formatTimestamp(data.occurredAt());
        String ctaLabel = safeText(data.ctaLabel(), "Open Admin Portal");
        String ctaUrl = buildAdminCtaUrl(data.ctaPath());

        Map<String, String> rows = new LinkedHashMap<>();
        if (data.details() != null) {
            rows.putAll(data.details());
        }
        rows.putIfAbsent("Event Type", eventType.replace('_', ' '));
        rows.putIfAbsent("Event Date & Time", occurredText);

        StringBuilder plain = new StringBuilder();
        plain.append("Hello System Administrator,\n\n");
        plain.append(headline).append(" [").append(severity).append("]\n\n");
        plain.append(description).append("\n\n");
        plain.append("EVENT DETAILS\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        if (hasText(data.noticeText())) {
            plain.append("\nNote: ").append(data.noticeText().trim()).append("\n");
        }
        plain.append("\n").append(ctaLabel).append(": ").append(ctaUrl).append("\n\n");
        plain.append("Carbon Tracker Administration System");

        String noticeBg = switch (severity) {
            case "CRITICAL" -> "#fff1f2";
            case "WARNING" -> "#fef3c7";
            case "SUCCESS" -> "#ecfdf5";
            default -> "#f8fafc";
        };
        String noticeBorder = switch (severity) {
            case "CRITICAL" -> "#fecdd3";
            case "WARNING" -> "#fde68a";
            case "SUCCESS" -> "#a7f3d0";
            default -> "#cbd5e1";
        };
        String noticeColor = switch (severity) {
            case "CRITICAL" -> "#9f1239";
            case "WARNING" -> "#92400e";
            case "SUCCESS" -> "#065f46";
            default -> "#334155";
        };
        String badgeLabel = switch (severity) {
            case "CRITICAL" -> "Carbon Tracker \u2022 Critical Admin Alert";
            case "WARNING" -> "Carbon Tracker \u2022 Admin Attention Required";
            case "SUCCESS" -> "Carbon Tracker \u2022 Admin Event Confirmation";
            default -> "Carbon Tracker \u2022 Admin Notification";
        };

        String noticeHtml = hasText(data.noticeText())
                ? "<div style=\"margin-top:20px;padding:14px 18px;background:" + noticeBg
                        + ";border-radius:10px;border:1px solid " + noticeBorder + ";\">"
                        + "<p style=\"margin:0;font-size:13px;color:" + noticeColor + ";line-height:1.55;\">"
                        + escape(data.noticeText().trim()) + "</p></div>"
                : "";

        String html = buildBrandedEmailHtml(
                "ltr",
                badgeLabel,
                headline,
                "Hello System Administrator,",
                description,
                "EVENT DETAILS",
                rows,
                rows.containsKey("Ticket ID") ? "Ticket ID" : null,
                ctaLabel,
                ctaUrl,
                noticeHtml,
                "Carbon Tracker Administration System",
                "Automated administrator alert \u2022 Carbon Tracker Sustainability Platform"
        );

        boolean sent = sendHtmlEmailWithRetry(recipient, subject, plain.toString(), html);
        if (sent) {
            log.info("Admin alert email delivered: eventType={}, recipient={}", eventType, recipient);
        } else {
            log.error("Failed delivering admin alert email: eventType={}, recipient={}", eventType, recipient);
        }
        return sent;
    }

    public void sendPasswordResetOtp(String recipientEmail, String otpCode, int expiryMinutes) {
        if (!isMailConfigured()) {
            log.warn("JavaMailSender is not configured. Skipping sending password reset OTP to: {}", recipientEmail);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        if (fromAddress != null && !fromAddress.isBlank()) {
            message.setFrom(fromAddress);
        }
        message.setTo(recipientEmail);
        message.setSubject("Carbon Tracker Password Reset Code");
        message.setText("Hello,\n\n"
                + "You requested a password reset for your Carbon Tracker account.\n\n"
                + "Your 6-digit verification code is:\n\n"
                + "    " + otpCode + "\n\n"
                + "This verification code will expire in " + expiryMinutes + " minutes.\n"
                + "For your security, never share this code with anyone.\n\n"
                + "If you did not request this password reset, please ignore this email or review your account security.\n\n"
                + "Best regards,\n"
                + "Carbon Tracker Eco Team");

        log.info("Sending password reset OTP email to recipient: {}", recipientEmail);
        mailSender.send(message);
        log.info("Password reset OTP email sent successfully to recipient: {}", recipientEmail);
    }

    public void sendSupportTicketResolvedEmail(
            String recipientEmail,
            String recipientName,
            String ticketNumber,
            String subject,
            String resolutionMessage
    ) {
        if (!hasText(recipientEmail)) {
            return;
        }
        if (!isMailConfigured()) {
            log.warn("JavaMailSender is not configured. Skipping support resolution email to: {}", recipientEmail);
            return;
        }
        try {
            EmailTemplateLocalization.SupportCopy copy = EmailTemplateLocalization.getSupportCopy("en");
            String greetingName = safeText(recipientName, "User");
            String ticketNum = safeText(ticketNumber, "CT-TICKET");
            String ticketSubject = safeText(subject, "Support Request");
            String resolvedTime = formatTimestamp(OffsetDateTime.now(ZoneOffset.UTC));
            String supportUrl = buildUserSupportCtaUrl(ticketNum);
            String emailSubject = "Carbon Tracker Support Ticket Resolved [" + ticketNum + "]";
            String confirmationIntro = "Your support ticket has been successfully resolved.";
            String closingLine = "Best regards, Carbon Tracker Support Team.";

            Map<String, String> rows = new LinkedHashMap<>();
            rows.put(copy.labelTicketId(), ticketNum);
            rows.put(copy.labelSubject(), ticketSubject);
            rows.put(copy.labelStatus(), "RESOLVED");
            rows.put("Resolved Date & Time", resolvedTime);

            boolean hasResolutionNotes = hasText(resolutionMessage);
            String resolutionText = hasResolutionNotes
                    ? resolutionMessage.trim()
                    : "Your ticket has been marked as resolved by our support team.";

            StringBuilder plain = new StringBuilder();
            plain.append("Hello ").append(greetingName).append(",\n\n");
            plain.append(confirmationIntro).append("\n\n");
            plain.append(copy.sectionHeading()).append("\n\n");
            rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
            plain.append("\nResolution Details:\n").append(resolutionText).append("\n\n");
            plain.append(copy.ctaButton()).append(": ").append(supportUrl).append("\n\n");
            plain.append(closingLine);

            String escapedResolutionHtml = escape(resolutionText)
                    .replace("\r\n", "\n")
                    .replace("\n", "<br/>");

            String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#ecfdf5;border-radius:10px;border:1px solid #a7f3d0;\">"
                    + "<p style=\"margin:0 0 8px;font-size:12px;font-weight:700;letter-spacing:0.04em;color:#065f46;text-transform:uppercase;\">"
                    + "Resolution Details</p>"
                    + "<p style=\"margin:0;font-size:14px;color:#0f172a;line-height:1.6;\">" + escapedResolutionHtml + "</p>"
                    + "</div>";

            String html = buildBrandedEmailHtml(
                    copy.dir(),
                    copy.badge(),
                    "Support Ticket Resolved",
                    "Hello " + greetingName + ",",
                    confirmationIntro,
                    copy.sectionHeading(),
                    rows,
                    copy.labelTicketId(),
                    copy.ctaButton(),
                    supportUrl,
                    noticeHtml,
                    closingLine,
                    copy.footerText()
            );

            boolean sent = sendHtmlEmailWithRetry(recipientEmail, emailSubject, plain.toString(), html);
            if (sent) {
                log.info("Support ticket resolution email sent to {} for ticket {}", recipientEmail, ticketNum);
            } else {
                log.warn("Failed to deliver support ticket resolution email to {} for ticket {}",
                        recipientEmail, ticketNum);
            }
        } catch (Exception ex) {
            log.warn("Failed to send support ticket resolution email to {} for ticket {}: {}",
                    recipientEmail, ticketNumber, ex.getMessage());
        }
    }

    /**
     * Sends a localized HTML + plain-text welcome email containing temporary employee login credentials.
     * Never logs the temporary password.
     */
    public boolean sendEmployeeCredentialsEmail(EmployeeCredentialEmailData data) {
        if (data == null || data.recipientEmail() == null || data.recipientEmail().isBlank()) {
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("SMTP credentials or JavaMailSender not configured. Skipping employee credential email to: {}",
                    data.recipientEmail());
            return false;
        }

        EmailTemplateLocalization.CredentialCopy copy =
                EmailTemplateLocalization.getCredentialCopy(data.languageCode());

        String orgName = safeText(data.organizationName(), "Carbon Tracker Organization");
        String empName = safeText(data.employeeName(), "Team Member");
        String loginUrl = normalizedBaseUrl() + "/login?mode=individual";
        String subject = String.format(copy.subjectTemplate(), orgName);

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelName(), empName);
        if (hasText(data.employeeCode())) {
            rows.put(copy.labelEmployeeId(), data.employeeCode().trim());
        }
        rows.put(copy.labelOrganization(), orgName);
        if (hasText(data.department())) {
            rows.put(copy.labelDepartment(), data.department().trim());
        }
        if (hasText(data.jobTitle())) {
            rows.put(copy.labelJobTitle(), data.jobTitle().trim());
        }
        rows.put(copy.labelEmail(), data.recipientEmail());
        rows.put(copy.labelTempPassword(), data.temporaryPassword());

        StringBuilder plain = new StringBuilder();
        plain.append(String.format(copy.greeting(), empName)).append("\n\n");
        plain.append(copy.welcomeLine()).append("\n\n");
        plain.append(String.format(copy.registeredLine(), orgName)).append("\n\n");
        plain.append(copy.detailsHeading()).append("\n\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        plain.append("\n").append(copy.loginUrlLabel()).append(": ").append(loginUrl).append("\n\n");
        plain.append(copy.securityHeading()).append(":\n");
        plain.append(copy.securityLine1()).append("\n");
        plain.append(copy.securityLine2()).append("\n");
        plain.append(copy.securityLine3()).append("\n\n");
        plain.append(copy.closing());

        String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#fef3c7;border-radius:10px;border:1px solid #fde68a;\">"
                + "<p style=\"margin:0 0 6px;font-size:12px;font-weight:700;letter-spacing:0.04em;color:#92400e;text-transform:uppercase;\">"
                + escape(copy.securityHeading()) + "</p>"
                + "<p style=\"margin:0 0 4px;font-size:13px;color:#78350f;line-height:1.5;\">" + escape(copy.securityLine1()) + "</p>"
                + "<p style=\"margin:0 0 4px;font-size:13px;color:#78350f;line-height:1.5;font-weight:600;\">" + escape(copy.securityLine2()) + "</p>"
                + "<p style=\"margin:0;font-size:13px;color:#78350f;line-height:1.5;\">" + escape(copy.securityLine3()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.welcomeLine(),
                String.format(copy.greeting(), empName),
                String.format(copy.registeredLine(), orgName),
                copy.detailsHeading(),
                rows,
                copy.labelTempPassword(),
                copy.ctaButton(),
                loginUrl,
                noticeHtml,
                copy.closing(),
                copy.footerText()
        );

        boolean sent = sendHtmlEmailWithRetry(data.recipientEmail(), subject, plain.toString(), html);
        if (sent) {
            log.info("Employee credential email (resend={}) delivered successfully to {} for organization {}",
                    data.isResend(), data.recipientEmail(), orgName);
        } else {
            log.error("Failed to deliver employee credential email (resend={}) to {} for organization {}",
                    data.isResend(), data.recipientEmail(), orgName);
        }
        return sent;
    }

    /**
     * Sends a localized HTML + plain-text congratulatory email when a carbon reduction goal is completed.
     */
    public boolean sendGoalCompletionEmail(GoalCompletionEmailData data) {
        return sendGoalCompletionEmailWithOutcome(data) == EmailSendOutcome.DELIVERED;
    }

    /**
     * Sends a localized HTML + plain-text congratulatory email when a carbon reduction goal is completed
     * and returns the delivery classification so callers can safely suppress retries on uncertain SMTP outcomes.
     */
    public EmailSendOutcome sendGoalCompletionEmailWithOutcome(GoalCompletionEmailData data) {
        if (data == null || data.recipientEmail() == null || data.recipientEmail().isBlank()) {
            return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
        }
        if (!isMailConfigured()) {
            log.warn("SMTP credentials or JavaMailSender not configured. Skipping goal completion email to: {}",
                    data.recipientEmail());
            return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
        }

        EmailTemplateLocalization.GoalCopy copy =
                EmailTemplateLocalization.getGoalCopy(data.languageCode());

        String userName = safeText(data.userName(), "Eco Champion");
        String goalTitle = safeText(data.goalTitle(), "Carbon Reduction Goal");
        String goalsUrl = normalizedBaseUrl() + "/goals";

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelGoal(), goalTitle);
        if (hasText(data.goalDescription())) {
            rows.put(copy.labelDescription(), data.goalDescription().trim());
        }
        if (data.targetReductionKg() != null) {
            rows.put(copy.labelTarget(), formatKg(data.targetReductionKg()));
        } else if (data.targetReductionPercentage() != null) {
            rows.put(copy.labelTarget(), formatPct(data.targetReductionPercentage()));
        }
        if (data.achievedReductionKg() != null) {
            rows.put(copy.labelAchieved(), formatKg(data.achievedReductionKg()));
        }
        if (data.completionPercentage() != null) {
            rows.put(copy.labelCompletion(), formatPct(data.completionPercentage()));
        }
        if (data.startDate() != null) {
            rows.put(copy.labelStartDate(), data.startDate().format(DateTimeFormatter.ISO_LOCAL_DATE));
        }
        if (data.completionDate() != null) {
            rows.put(copy.labelCompletedDate(), data.completionDate().format(DateTimeFormatter.ISO_LOCAL_DATE));
        }

        StringBuilder plain = new StringBuilder();
        plain.append(String.format(copy.greeting(), userName)).append("\n\n");
        plain.append(copy.congratsHeadline()).append("\n\n");
        plain.append(copy.congratsSubline()).append("\n\n");
        plain.append(copy.sectionHeading()).append("\n\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        plain.append("\n").append(copy.encouragement1()).append("\n");
        plain.append(copy.encouragement2()).append("\n");
        plain.append(copy.encouragement3()).append("\n\n");
        plain.append(goalsUrl).append("\n\n");
        plain.append(copy.closing());

        String encouragementHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#ecfdf5;border-radius:10px;border:1px solid #a7f3d0;\">"
                + "<p style=\"margin:0 0 4px;font-size:13px;color:#065f46;line-height:1.5;\">" + escape(copy.encouragement1()) + "</p>"
                + "<p style=\"margin:0 0 4px;font-size:13px;color:#065f46;line-height:1.5;\">" + escape(copy.encouragement2()) + "</p>"
                + "<p style=\"margin:0;font-size:13px;color:#047857;font-weight:600;line-height:1.5;\">" + escape(copy.encouragement3()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.congratsHeadline(),
                String.format(copy.greeting(), userName),
                copy.congratsSubline(),
                copy.sectionHeading(),
                rows,
                null,
                copy.ctaButton(),
                goalsUrl,
                encouragementHtml,
                copy.closing(),
                copy.footerText()
        );

        EmailSendOutcome outcome = sendHtmlEmailWithOutcome(data.recipientEmail(), copy.subject(), plain.toString(), html);
        if (outcome == EmailSendOutcome.DELIVERED) {
            log.info("Goal completion email delivered successfully to {} for goal '{}'",
                    data.recipientEmail(), goalTitle);
        } else if (outcome == EmailSendOutcome.UNCERTAIN_DELIVERY) {
            log.warn("Goal completion email had uncertain SMTP delivery outcome for {} (goal='{}'); automatic resend suppressed",
                    data.recipientEmail(), goalTitle);
        } else {
            log.error("Failed to deliver goal completion email to {} for goal '{}'",
                    data.recipientEmail(), goalTitle);
        }
        return outcome;
    }

    /**
     * Sends an HTML + plain-text confirmation email when a user submits a new support ticket.
     */
    public boolean sendSupportTicketSubmittedEmail(SupportTicketSubmittedEmailData data) {
        if (data == null || !hasText(data.recipientEmail())) {
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("JavaMailSender is not configured. Skipping support ticket confirmation email to: {}",
                    data.recipientEmail());
            return false;
        }

        EmailTemplateLocalization.SupportCopy copy =
                EmailTemplateLocalization.getSupportCopy(data.languageCode());

        String recipientName = safeText(data.recipientName(), "User");
        String ticketNumber = safeText(data.ticketNumber(), "CT-TICKET");
        String ticketSubject = safeText(data.subject(), "Support Request");
        String categoryName = safeText(data.categoryDisplayName(), "General Query");
        String submittedTime = formatTimestamp(data.submittedAt());
        String supportUrl = buildUserSupportCtaUrl(ticketNumber);
        String emailSubject = String.format(copy.submittedSubjectTemplate(), ticketNumber);

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelTicketId(), ticketNumber);
        rows.put(copy.labelSubject(), ticketSubject);
        rows.put(copy.labelCategory(), categoryName);
        rows.put(copy.labelSubmittedAt(), submittedTime);
        rows.put(copy.labelStatus(), "OPEN");

        StringBuilder plain = new StringBuilder();
        plain.append(String.format(copy.greeting(), recipientName)).append("\n\n");
        plain.append(copy.submittedIntro()).append("\n\n");
        plain.append(copy.sectionHeading()).append("\n\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        plain.append("\n").append(copy.submittedReviewNotice()).append("\n\n");
        plain.append(copy.ctaButton()).append(": ").append(supportUrl).append("\n\n");
        plain.append(copy.closing());

        String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#ecfdf5;border-radius:10px;border:1px solid #a7f3d0;\">"
                + "<p style=\"margin:0;font-size:13px;color:#065f46;line-height:1.6;\">"
                + escape(copy.submittedReviewNotice()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.submittedHeadline(),
                String.format(copy.greeting(), recipientName),
                copy.submittedIntro(),
                copy.sectionHeading(),
                rows,
                copy.labelTicketId(),
                copy.ctaButton(),
                supportUrl,
                noticeHtml,
                copy.closing(),
                copy.footerText()
        );

        boolean sent = sendHtmlEmailWithRetry(data.recipientEmail(), emailSubject, plain.toString(), html);
        if (sent) {
            log.info("Support ticket submission email sent to {} for ticket {}", data.recipientEmail(), ticketNumber);
        } else {
            log.warn("Failed to deliver support ticket submission email to {} for ticket {}",
                    data.recipientEmail(), ticketNumber);
        }
        return sent;
    }

    /**
     * Sends an HTML + plain-text notification email when a support ticket transitions to IN_PROGRESS.
     */
    public boolean sendSupportTicketInProgressEmail(SupportTicketInProgressEmailData data) {
        if (data == null || !hasText(data.recipientEmail())) {
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("JavaMailSender is not configured. Skipping support IN_PROGRESS email to: {}",
                    data.recipientEmail());
            return false;
        }

        EmailTemplateLocalization.SupportCopy copy =
                EmailTemplateLocalization.getSupportCopy(data.languageCode());

        String recipientName = safeText(data.recipientName(), "User");
        String ticketNumber = safeText(data.ticketNumber(), "CT-TICKET");
        String ticketSubject = safeText(data.subject(), "Support Request");
        String updatedTime = formatTimestamp(data.updatedAt());
        String supportUrl = buildUserSupportCtaUrl(ticketNumber);
        String emailSubject = String.format(copy.inProgressSubjectTemplate(), ticketNumber);

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelTicketId(), ticketNumber);
        rows.put(copy.labelSubject(), ticketSubject);
        rows.put(copy.labelStatus(), "IN PROGRESS");
        rows.put(copy.labelUpdatedAt(), updatedTime);

        StringBuilder plain = new StringBuilder();
        plain.append(String.format(copy.greeting(), recipientName)).append("\n\n");
        plain.append(copy.inProgressIntro()).append("\n\n");
        plain.append(copy.sectionHeading()).append("\n\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        plain.append("\n").append(copy.inProgressNotice()).append("\n\n");
        plain.append(copy.ctaButton()).append(": ").append(supportUrl).append("\n\n");
        plain.append(copy.closing());

        String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#fef3c7;border-radius:10px;border:1px solid #fde68a;\">"
                + "<p style=\"margin:0;font-size:13px;color:#78350f;line-height:1.6;\">"
                + escape(copy.inProgressNotice()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.inProgressHeadline(),
                String.format(copy.greeting(), recipientName),
                copy.inProgressIntro(),
                copy.sectionHeading(),
                rows,
                copy.labelTicketId(),
                copy.ctaButton(),
                supportUrl,
                noticeHtml,
                copy.closing(),
                copy.footerText()
        );

        boolean sent = sendHtmlEmailWithRetry(data.recipientEmail(), emailSubject, plain.toString(), html);
        if (sent) {
            log.info("Support ticket IN_PROGRESS email sent to {} for ticket {}", data.recipientEmail(), ticketNumber);
        } else {
            log.warn("Failed to deliver support ticket IN_PROGRESS email to {} for ticket {}",
                    data.recipientEmail(), ticketNumber);
        }
        return sent;
    }

    /**
     * Sends an HTML + plain-text notification email when an Admin posts a new reply to a ticket.
     * Escapes message content before rendering HTML.
     */
    public boolean sendSupportTicketAdminReplyEmail(SupportTicketAdminReplyEmailData data) {
        if (data == null || !hasText(data.recipientEmail())) {
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("JavaMailSender is not configured. Skipping support admin reply email to: {}",
                    data.recipientEmail());
            return false;
        }

        EmailTemplateLocalization.SupportCopy copy =
                EmailTemplateLocalization.getSupportCopy(data.languageCode());

        String recipientName = safeText(data.recipientName(), "User");
        String ticketNumber = safeText(data.ticketNumber(), "CT-TICKET");
        String ticketSubject = safeText(data.subject(), "Support Request");
        String safeMessage = safeText(data.adminMessage(), "");
        String repliedTime = formatTimestamp(data.repliedAt());
        String supportUrl = buildUserSupportCtaUrl(ticketNumber);
        String emailSubject = String.format(copy.adminReplySubjectTemplate(), ticketNumber);

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelTicketId(), ticketNumber);
        rows.put(copy.labelSubject(), ticketSubject);
        rows.put(copy.labelRepliedAt(), repliedTime);

        StringBuilder plain = new StringBuilder();
        plain.append(String.format(copy.greeting(), recipientName)).append("\n\n");
        plain.append(copy.adminReplyIntro()).append("\n\n");
        plain.append(copy.sectionHeading()).append("\n\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        plain.append("\n").append(copy.adminReplyMessageLabel()).append(":\n").append(safeMessage).append("\n\n");
        plain.append(copy.adminReplyLoginInstruction()).append("\n");
        plain.append(copy.ctaButton()).append(": ").append(supportUrl).append("\n\n");
        plain.append(copy.closing());

        String escapedMessageHtml = escape(safeMessage)
                .replace("\r\n", "\n")
                .replace("\n", "<br/>");

        String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#ecfdf5;border-radius:10px;border:1px solid #a7f3d0;\">"
                + "<p style=\"margin:0 0 8px;font-size:12px;font-weight:700;letter-spacing:0.04em;color:#065f46;text-transform:uppercase;\">"
                + escape(copy.adminReplyMessageLabel()) + "</p>"
                + "<p style=\"margin:0 0 10px;font-size:14px;color:#0f172a;line-height:1.6;\">" + escapedMessageHtml + "</p>"
                + "<p style=\"margin:0;font-size:13px;color:#047857;line-height:1.5;\">"
                + escape(copy.adminReplyLoginInstruction()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.adminReplyHeadline(),
                String.format(copy.greeting(), recipientName),
                copy.adminReplyIntro(),
                copy.sectionHeading(),
                rows,
                copy.labelTicketId(),
                copy.ctaButton(),
                supportUrl,
                noticeHtml,
                copy.closing(),
                copy.footerText()
        );

        boolean sent = sendHtmlEmailWithRetry(data.recipientEmail(), emailSubject, plain.toString(), html);
        if (sent) {
            log.info("Support admin reply email sent to {} for ticket {}", data.recipientEmail(), ticketNumber);
        } else {
            log.warn("Failed to deliver support admin reply email to {} for ticket {}",
                    data.recipientEmail(), ticketNumber);
        }
        return sent;
    }

    /**
     * Sends a creative, localized Welcome Email when a newly created user or organization
     * completes their first sign-in. Never contains passwords, OTPs, or tokens.
     */
    public boolean sendWelcomeEmail(WelcomeEmailData data) {
        if (data == null || !hasText(data.recipientEmail())) {
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("JavaMailSender is not configured. Skipping welcome email to: {}", data.recipientEmail());
            return false;
        }

        EmailTemplateLocalization.WelcomeCopy copy =
                EmailTemplateLocalization.getWelcomeCopy(data.languageCode());

        boolean isOrg = "ORGANIZATION".equalsIgnoreCase(data.accountType());
        boolean isAdmin = "ADMIN".equalsIgnoreCase(data.accountType());

        String fallbackName = isOrg ? "Organization Partner" : "Eco Explorer";
        String recipientName = safeText(data.recipientName(), fallbackName);
        String baseUrl = normalizedBaseUrl();
        String dashboardPath = isOrg ? "/org/dashboard" : (isAdmin ? "/admin/dashboard" : "/dashboard");
        String dashboardUrl = baseUrl + dashboardPath;
        String supportUrl = isAdmin ? baseUrl + "/admin/support" : baseUrl + "/support";

        String[][] steps = isOrg
                ? new String[][]{
                        {copy.orgStep1Title(), copy.orgStep1Desc()},
                        {copy.orgStep2Title(), copy.orgStep2Desc()},
                        {copy.orgStep3Title(), copy.orgStep3Desc()},
                        {copy.orgStep4Title(), copy.orgStep4Desc()}
                }
                : new String[][]{
                        {copy.step1Title(), copy.step1Desc()},
                        {copy.step2Title(), copy.step2Desc()},
                        {copy.step3Title(), copy.step3Desc()},
                        {copy.step4Title(), copy.step4Desc()}
                };

        String[] features = isOrg
                ? new String[]{
                        copy.orgFeatureDashboard(),
                        copy.orgFeatureEmployees(),
                        copy.orgFeatureAnalytics(),
                        copy.orgFeatureProfile(),
                        copy.orgFeatureSettings()
                }
                : new String[]{
                        copy.featureDashboard(),
                        copy.featureAi(),
                        copy.featureGoals(),
                        copy.featureLeaderboard(),
                        copy.featureBadges(),
                        copy.featureAnalytics()
                };

        StringBuilder plain = new StringBuilder();
        plain.append(copy.badge()).append("\n\n");
        plain.append(copy.headline()).append("\n\n");
        plain.append(String.format(copy.greeting(), recipientName)).append("\n\n");
        plain.append(copy.welcomeLine1()).append("\n");
        plain.append(copy.welcomeLine2()).append("\n\n");
        plain.append(copy.gettingStartedHeading()).append("\n\n");
        for (String[] step : steps) {
            plain.append(step[0]).append("\n").append(step[1]).append("\n\n");
        }
        plain.append(copy.featuresHeading()).append("\n");
        for (String feature : features) {
            plain.append("• ").append(feature).append("\n");
        }
        plain.append("\n").append(copy.ctaButton()).append(": ").append(dashboardUrl).append("\n\n");
        plain.append(copy.mottoLine1()).append("\n");
        plain.append(copy.mottoLine2()).append("\n\n");
        plain.append(copy.closingGreeting()).append("\n");
        plain.append(copy.closingTeam()).append("\n\n");
        plain.append(copy.supportLinkLabel()).append(": ").append(supportUrl).append("\n");
        plain.append(copy.footerText());

        String html = buildWelcomeEmailHtml(copy, recipientName, steps, features, dashboardUrl, supportUrl);

        boolean sent = sendHtmlEmailWithRetry(data.recipientEmail(), copy.subject(), plain.toString(), html);
        if (sent) {
            log.info("Welcome email delivered successfully to {} (accountType={})",
                    data.recipientEmail(), isOrg ? "ORGANIZATION" : (isAdmin ? "ADMIN" : "USER"));
        } else {
            log.warn("Failed to deliver welcome email to {} (accountType={})",
                    data.recipientEmail(), isOrg ? "ORGANIZATION" : (isAdmin ? "ADMIN" : "USER"));
        }
        return sent;
    }

    public boolean sendAdminOrganizationVerificationRequestEmail(AdminOrganizationVerificationRequestEmailData data) {
        if (data == null || !hasText(data.adminRecipientEmail())) {
            log.warn("Skipping ADMIN_ORG_VERIFICATION_REQUEST email: missing admin recipient address (orgId={})",
                    data != null ? data.organizationId() : null);
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("SMTP is not configured. Skipping ADMIN_ORG_VERIFICATION_REQUEST email for orgId={} recipient={}",
                    data.organizationId(), data.adminRecipientEmail());
            return false;
        }

        String recipient = data.adminRecipientEmail().trim();
        String subject = "New Organization Verification Request - Carbon Tracker";
        String reviewUrl = normalizedBaseUrl() + "/admin/organization-verification/" + data.organizationId();
        String submittedTime = formatTimestamp(data.submittedAt());

        String orgName = safeText(data.organizationName(), "Organization");
        String legalName = safeText(data.legalOrganizationName(), orgName);
        String docSummary = hasText(data.submittedDocumentSummary())
                ? data.submittedDocumentSummary().trim()
                : String.valueOf(data.documentCount());

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put("Organization Name", orgName);
        if (!legalName.equalsIgnoreCase(orgName)) {
            rows.put("Legal Organization Name", legalName);
        } else {
            rows.put("Legal Organization Name", legalName);
        }
        rows.put("Organization Email", safeText(data.organizationEmail(), "-"));
        rows.put("Organization Type", safeText(data.organizationType(), "-"));
        rows.put("Industry", safeText(data.industry(), "-"));
        if (hasText(data.registrationNumber())) {
            rows.put("Registration Number", data.registrationNumber().trim());
        }
        if (hasText(data.taxId())) {
            rows.put("GSTIN / Tax ID", data.taxId().trim());
        }
        rows.put("Contact Person Name", safeText(data.contactPersonName(), "-"));
        rows.put("Contact Person Designation", safeText(data.contactPersonDesignation(), "-"));
        rows.put("Mobile Number", safeText(data.mobileNumber(), "-"));
        rows.put("Organization Address", safeText(data.organizationAddress(), "-"));
        rows.put("Employee Size", safeText(data.employeeSize(), "-"));
        rows.put("Submitted Date & Time", submittedTime);
        rows.put("Submitted Documents", docSummary);

        String intro = "A new organization registration has been submitted and is awaiting administrative review and verification.";
        StringBuilder plain = new StringBuilder();
        plain.append("Hello System Administrator,\n\n");
        plain.append(intro).append("\n\n");
        rows.forEach((k, v) -> plain.append(k).append(": ").append(v).append("\n"));
        plain.append("\nReview Organization Application: ").append(reviewUrl).append("\n\n");
        plain.append("Carbon Tracker Administration");

        String noticeHtml = "<div style=\"margin-top:20px;padding:14px 16px;background:#f8fafc;border-radius:10px;border:1px solid #cbd5e1;\">"
                + "<p style=\"margin:0;font-size:13px;color:#475569;line-height:1.55;\">"
                + "Submitted documents are securely stored in private storage and can be previewed or downloaded only after signing in to the Carbon Tracker Admin Dashboard."
                + "</p></div>";

        String html = buildBrandedEmailHtml(
                "ltr",
                "Carbon Tracker \u2022 Admin Verification Alert",
                "New Organization Verification Request",
                "Hello System Administrator,",
                intro,
                "ORGANIZATION APPLICATION DETAILS",
                rows,
                "Organization Email",
                "Review Organization Application",
                reviewUrl,
                noticeHtml,
                "Carbon Tracker Administration System",
                "Carbon Tracker Sustainability Platform \u2022 Track, Analyze & Reduce Carbon Emissions"
        );

        log.info("Sending ADMIN_ORG_VERIFICATION_REQUEST HTML email to={} for orgId={}", recipient, data.organizationId());
        boolean sent = sendHtmlEmailWithRetry(recipient, subject, plain.toString(), html);
        if (sent) {
            log.info("ADMIN_ORG_VERIFICATION_REQUEST email delivered successfully to={} for orgId={}",
                    recipient, data.organizationId());
        } else {
            log.error("Failed to deliver ADMIN_ORG_VERIFICATION_REQUEST email to={} for orgId={}",
                    recipient, data.organizationId());
        }
        return sent;
    }

    public boolean sendOrganizationApprovedEmail(OrganizationVerificationDecisionEmailData data) {
        if (data == null || !hasText(data.recipientEmail())) {
            log.warn("Skipping ORG_VERIFICATION_APPROVED email: missing organization recipient email (orgId={})",
                    data != null ? data.organizationId() : null);
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("SMTP is not configured. Skipping ORG_VERIFICATION_APPROVED email for orgId={} recipient={}",
                    data.organizationId(), data.recipientEmail());
            return false;
        }

        String recipient = data.recipientEmail().trim();
        OrganizationVerificationEmailLocalization.ApprovalCopy copy =
                OrganizationVerificationEmailLocalization.getApprovalCopy(data.languageCode());
        String orgName = safeText(data.organizationName(), "Organization");
        String signInUrl = normalizedBaseUrl() + "/login?mode=organization";

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelOrganization(), orgName);
        rows.put(copy.labelEmail(), recipient);
        rows.put(copy.labelStatus(), copy.statusApproved());

        StringBuilder plain = new StringBuilder();
        plain.append(copy.greeting()).append("\n\n");
        plain.append(copy.intro()).append("\n\n");
        plain.append(copy.bodyParagraph1()).append("\n\n");
        plain.append(copy.bodyParagraph2()).append("\n\n");
        plain.append(copy.bodyParagraph3()).append("\n\n");
        plain.append(copy.ctaButton()).append(": ").append(signInUrl).append("\n\n");
        plain.append(copy.closing());

        String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#ecfdf5;border-radius:10px;border:1px solid #a7f3d0;\">"
                + "<p style=\"margin:0 0 8px;font-size:14px;font-weight:700;color:#065f46;\">" + escape(copy.bodyParagraph1()) + "</p>"
                + "<p style=\"margin:0 0 8px;font-size:14px;color:#0f172a;line-height:1.6;\">" + escape(copy.bodyParagraph2()) + "</p>"
                + "<p style=\"margin:0;font-size:14px;color:#047857;line-height:1.6;\">" + escape(copy.bodyParagraph3()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.headline(),
                copy.greeting(),
                copy.intro(),
                copy.sectionHeading(),
                rows,
                copy.labelStatus(),
                copy.ctaButton(),
                signInUrl,
                noticeHtml,
                copy.closing(),
                copy.footerText()
        );

        log.info("Sending ORG_VERIFICATION_APPROVED HTML email to={} for orgId={} (lang={})",
                recipient, data.organizationId(), safeText(data.languageCode(), "en"));
        boolean sent = sendHtmlEmailWithRetry(recipient, copy.subject(), plain.toString(), html);
        if (sent) {
            log.info("ORG_VERIFICATION_APPROVED email delivered successfully to={} for orgId={}",
                    recipient, data.organizationId());
        } else {
            log.error("Failed to deliver ORG_VERIFICATION_APPROVED email to={} for orgId={}",
                    recipient, data.organizationId());
        }
        return sent;
    }

    public boolean sendOrganizationRejectedEmail(OrganizationVerificationDecisionEmailData data) {
        if (data == null || !hasText(data.recipientEmail())) {
            log.warn("Skipping ORG_VERIFICATION_REJECTED email: missing organization recipient email (orgId={})",
                    data != null ? data.organizationId() : null);
            return false;
        }
        if (!isMailConfigured()) {
            log.warn("SMTP is not configured. Skipping ORG_VERIFICATION_REJECTED email for orgId={} recipient={}",
                    data.organizationId(), data.recipientEmail());
            return false;
        }

        String recipient = data.recipientEmail().trim();
        OrganizationVerificationEmailLocalization.RejectionCopy copy =
                OrganizationVerificationEmailLocalization.getRejectionCopy(data.languageCode());
        String orgName = safeText(data.organizationName(), "Organization");
        String reason = safeText(data.rejectionReason(), "Additional verification details are required.");
        String loginUrl = normalizedBaseUrl() + "/login?mode=organization";

        Map<String, String> rows = new LinkedHashMap<>();
        rows.put(copy.labelOrganization(), orgName);
        rows.put(copy.labelEmail(), recipient);
        rows.put(copy.labelStatus(), copy.statusRejected());

        StringBuilder plain = new StringBuilder();
        plain.append(String.format(copy.greeting(), orgName)).append("\n\n");
        plain.append(copy.intro()).append("\n\n");
        plain.append(copy.reasonHeading()).append(": ").append(reason).append("\n\n");
        plain.append(copy.contactNotice()).append("\n\n");
        plain.append(copy.closing());

        String escapedReason = escape(reason).replace("\r\n", "\n").replace("\n", "<br/>");
        String noticeHtml = "<div style=\"margin-top:20px;padding:16px 18px;background:#fff1f2;border-radius:10px;border:1px solid #fecdd3;\">"
                + "<p style=\"margin:0 0 8px;font-size:12px;font-weight:700;letter-spacing:0.04em;color:#9f1239;text-transform:uppercase;\">"
                + escape(copy.reasonHeading()) + "</p>"
                + "<p style=\"margin:0 0 10px;font-size:14px;color:#0f172a;line-height:1.6;\">" + escapedReason + "</p>"
                + "<p style=\"margin:0;font-size:13px;color:#475569;line-height:1.5;\">" + escape(copy.contactNotice()) + "</p>"
                + "</div>";

        String html = buildBrandedEmailHtml(
                copy.dir(),
                copy.badge(),
                copy.headline(),
                String.format(copy.greeting(), orgName),
                copy.intro(),
                copy.sectionHeading(),
                rows,
                null,
                copy.ctaButton(),
                loginUrl,
                noticeHtml,
                copy.closing(),
                copy.footerText()
        );

        log.info("Sending ORG_VERIFICATION_REJECTED HTML email to={} for orgId={} (lang={})",
                recipient, data.organizationId(), safeText(data.languageCode(), "en"));
        boolean sent = sendHtmlEmailWithRetry(recipient, copy.subject(), plain.toString(), html);
        if (sent) {
            log.info("ORG_VERIFICATION_REJECTED email delivered successfully to={} for orgId={}",
                    recipient, data.organizationId());
        } else {
            log.error("Failed to deliver ORG_VERIFICATION_REJECTED email to={} for orgId={}",
                    recipient, data.organizationId());
        }
        return sent;
    }

    protected boolean sendHtmlEmailWithRetry(String to, String subject, String plainText, String htmlBody) {
        return sendHtmlEmailWithOutcome(to, subject, plainText, htmlBody) == EmailSendOutcome.DELIVERED;
    }

    protected EmailSendOutcome sendHtmlEmailWithOutcome(String to, String subject, String plainText, String htmlBody) {
        if (!isMailConfigured()) {
            return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
        }
        for (int attempt = 1; attempt <= MAX_SMTP_ATTEMPTS; attempt++) {
            try {
                MimeMessage mimeMessage = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
                if (hasText(fromAddress)) {
                    helper.setFrom(fromAddress.trim());
                }
                helper.setTo(to);
                helper.setSubject(subject);
                helper.setText(plainText, htmlBody);
                mailSender.send(mimeMessage);
                return EmailSendOutcome.DELIVERED;
            } catch (RuntimeException ex) {
                EmailSendOutcome failureOutcome = classifyDeliveryFailure(ex);
                if (failureOutcome == EmailSendOutcome.UNCERTAIN_DELIVERY) {
                    log.error("SMTP delivery outcome uncertain on attempt {}/{} for recipient={} ({}): {}. Suppressing automatic retry to prevent duplicate delivery.",
                            attempt, MAX_SMTP_ATTEMPTS, to, ex.getClass().getSimpleName(), ex.getMessage(), ex);
                    return EmailSendOutcome.UNCERTAIN_DELIVERY;
                }
                log.error("Pre-acceptance SMTP delivery failure on attempt {}/{} for recipient={} ({}): {}",
                        attempt, MAX_SMTP_ATTEMPTS, to, ex.getClass().getSimpleName(), ex.getMessage(), ex);
                if (attempt < MAX_SMTP_ATTEMPTS) {
                    try {
                        Thread.sleep(250L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
                    }
                }
            } catch (Exception ex) {
                log.error("Failed constructing MIME email attempt {}/{} for recipient={} ({}): {}",
                        attempt, MAX_SMTP_ATTEMPTS, to, ex.getClass().getSimpleName(), ex.getMessage(), ex);
                return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
            }
        }
        return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
    }

    /**
     * Classifies an SMTP/JavaMail exception into a definite pre-acceptance failure (safe to retry)
     * or an uncertain delivery outcome (do not automatically resend, because SMTP may have already accepted DATA).
     */
    protected EmailSendOutcome classifyDeliveryFailure(Throwable ex) {
        if (ex == null) {
            return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
        }

        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        return inspectThrowableForOutcome(ex, visited, false);
    }

    private EmailSendOutcome inspectThrowableForOutcome(
            Throwable throwable,
            Set<Throwable> visited,
            boolean insideMailConnect) {
        if (throwable == null || !visited.add(throwable)) {
            return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
        }

        if (throwable instanceof MailAuthenticationException
                || throwable instanceof AuthenticationFailedException
                || throwable instanceof MailPreparationException
                || throwable instanceof ConnectException
                || throwable instanceof UnknownHostException
                || throwable instanceof NoRouteToHostException
                || throwable instanceof PortUnreachableException
                || throwable instanceof BindException
                || throwable instanceof SSLHandshakeException) {
            return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
        }

        boolean isMailConnect = insideMailConnect
                || throwable.getClass().getSimpleName().contains("MailConnectException");

        if (throwable instanceof SocketTimeoutException) {
            String msg = throwable.getMessage() != null ? throwable.getMessage().toLowerCase(Locale.ROOT) : "";
            if (isMailConnect || msg.contains("connect timed out")) {
                return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
            }
            return EmailSendOutcome.UNCERTAIN_DELIVERY;
        }

        if (throwable instanceof EOFException || throwable instanceof SocketException) {
            return EmailSendOutcome.UNCERTAIN_DELIVERY;
        }

        if (throwable instanceof MailSendException mse && mse.getFailedMessages() != null) {
            for (Exception failedEx : mse.getFailedMessages().values()) {
                if (inspectThrowableForOutcome(failedEx, visited, isMailConnect) == EmailSendOutcome.UNCERTAIN_DELIVERY) {
                    return EmailSendOutcome.UNCERTAIN_DELIVERY;
                }
            }
        }

        if (throwable instanceof MessagingException me && me.getNextException() != null) {
            if (inspectThrowableForOutcome(me.getNextException(), visited, isMailConnect) == EmailSendOutcome.UNCERTAIN_DELIVERY) {
                return EmailSendOutcome.UNCERTAIN_DELIVERY;
            }
        }

        if (throwable.getCause() != null) {
            if (inspectThrowableForOutcome(throwable.getCause(), visited, isMailConnect) == EmailSendOutcome.UNCERTAIN_DELIVERY) {
                return EmailSendOutcome.UNCERTAIN_DELIVERY;
            }
        }

        if (!(throwable instanceof SendFailedException)) {
            String msg = throwable.getMessage() != null ? throwable.getMessage().toLowerCase(Locale.ROOT) : "";
            if (!isMailConnect && (msg.contains("read timed out")
                    || msg.contains("receive timed out")
                    || msg.contains("unexpected eof")
                    || msg.contains("connection reset")
                    || msg.contains("broken pipe")
                    || msg.contains("acknowledg")
                    || msg.contains("uncertain"))) {
                return EmailSendOutcome.UNCERTAIN_DELIVERY;
            }
        }

        return EmailSendOutcome.FAILED_PRE_ACCEPTANCE;
    }

    private boolean isMailConfigured() {
        if (mailSender == null) {
            log.warn("JavaMailSender bean is null.");
            return false;
        }
        if (mailSender instanceof JavaMailSenderImpl impl) {
            if (!hasText(impl.getHost())) {
                log.warn("SMTP host is not configured (spring.mail.host).");
                return false;
            }
            String authProp = impl.getJavaMailProperties() != null
                    ? String.valueOf(impl.getJavaMailProperties().getOrDefault("mail.smtp.auth", "false"))
                    : "false";
            if ("true".equalsIgnoreCase(authProp)) {
                if (!hasText(impl.getUsername())) {
                    log.warn("SMTP username missing; set MAIL_USERNAME or spring.mail.username.");
                    return false;
                }
                if (!hasText(impl.getPassword())) {
                    log.warn("SMTP password missing; set MAIL_PASSWORD or spring.mail.password.");
                    return false;
                }
            }
        }
        return true;
    }

    private String normalizedBaseUrl() {
        String base = (frontendUrl == null || frontendUrl.isBlank()) ? "http://localhost:5173" : frontendUrl.trim();
        return base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    private String buildUserSupportCtaUrl(String ticketNumber) {
        String base = normalizedBaseUrl() + "/support";
        if (!hasText(ticketNumber)) {
            return base + "?mode=individual";
        }
        return base + "?ticket=" + URLEncoder.encode(ticketNumber.trim(), StandardCharsets.UTF_8) + "&mode=individual";
    }

    /**
     * Resolves an Admin Portal CTA URL against the configured frontend base URL.
     * Guarantees relative Admin email links always stay under /admin/* routes
     * and avoids double slashes when base URL ends with '/'.
     */
    private String buildAdminCtaUrl(String ctaPath) {
        String base = normalizedBaseUrl();
        if (!hasText(ctaPath)) {
            return base + "/admin/dashboard";
        }
        String trimmed = ctaPath.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        String normalizedPath = trimmed.startsWith("/") ? trimmed : "/" + trimmed;
        normalizedPath = normalizedPath.replaceAll("^/+", "/");
        if (!normalizedPath.equals("/admin")
                && !normalizedPath.startsWith("/admin/")
                && !normalizedPath.startsWith("/admin?")) {
            log.warn("Admin email CTA path '{}' is outside /admin/*; falling back to /admin/dashboard", ctaPath);
            normalizedPath = "/admin/dashboard";
        }
        return base + normalizedPath;
    }

    private String buildBrandedEmailHtml(
            String dir,
            String badge,
            String headline,
            String greeting,
            String intro,
            String sectionHeading,
            Map<String, String> detailRows,
            String highlightCodeKey,
            String ctaLabel,
            String ctaUrl,
            String noticeHtml,
            String closingLine,
            String footerLine
    ) {
        boolean isRtl = "rtl".equalsIgnoreCase(dir);
        String align = isRtl ? "right" : "left";

        StringBuilder rowsHtml = new StringBuilder();
        for (Map.Entry<String, String> entry : detailRows.entrySet()) {
            boolean isHighlight = highlightCodeKey != null && highlightCodeKey.equals(entry.getKey());
            String valueHtml = isHighlight
                    ? "<code style=\"display:inline-block;padding:4px 10px;border-radius:6px;background:#ecfdf5;border:1px solid #a7f3d0;color:#065f46;font-family:Consolas,Monaco,monospace;font-size:14px;font-weight:700;\">"
                            + escape(entry.getValue()) + "</code>"
                    : "<span style=\"font-size:14px;font-weight:600;color:#0f172a;\">" + escape(entry.getValue()) + "</span>";

            rowsHtml.append("<tr>")
                    .append("<td style=\"padding:10px 12px;border-bottom:1px solid #e2e8f0;font-size:13px;color:#475569;font-weight:600;width:40%;text-align:")
                    .append(align).append(";\">").append(escape(entry.getKey())).append("</td>")
                    .append("<td style=\"padding:10px 12px;border-bottom:1px solid #e2e8f0;text-align:")
                    .append(align).append(";\">").append(valueHtml).append("</td>")
                    .append("</tr>");
        }

        return "<!DOCTYPE html>"
                + "<html dir=\"" + escape(dir) + "\">"
                + "<head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\"></head>"
                + "<body style=\"margin:0;padding:0;background-color:#f1f5f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"background-color:#f1f5f9;padding:24px 12px;\">"
                + "<tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"600\" cellspacing=\"0\" cellpadding=\"0\" dir=\"" + escape(dir) + "\" "
                + "style=\"max-width:600px;width:100%;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #e2e8f0;box-shadow:0 4px 18px rgba(15,23,42,0.06);\">"
                // Header with inline emblem crest (no external image failure risk)
                + "<tr><td style=\"background:linear-gradient(135deg,#062c21 0%,#0b3d2e 55%,#047857 100%);padding:28px 32px;text-align:" + align + ";\">"
                + "<table role=\"presentation\" cellspacing=\"0\" cellpadding=\"0\"><tr>"
                + "<td style=\"vertical-align:middle;\"><div style=\"width:38px;height:38px;border-radius:10px;background:#10b981;color:#ffffff;font-weight:800;font-size:18px;line-height:38px;text-align:center;\">C</div></td>"
                + "<td style=\"padding-" + (isRtl ? "right" : "left") + ":12px;vertical-align:middle;\">"
                + "<div style=\"font-size:18px;font-weight:800;color:#ffffff;letter-spacing:-0.01em;\">Carbon Tracker</div>"
                + "<div style=\"font-size:11px;font-weight:600;color:#a7f3d0;letter-spacing:0.05em;text-transform:uppercase;\">" + escape(badge) + "</div>"
                + "</td></tr></table>"
                + "<h1 style=\"margin:20px 0 0;font-size:22px;line-height:1.3;font-weight:800;color:#ffffff;\">" + escape(headline) + "</h1>"
                + "</td></tr>"
                // Body
                + "<tr><td style=\"padding:28px 32px;text-align:" + align + ";color:#1e293b;\">"
                + "<p style=\"margin:0 0 12px;font-size:15px;font-weight:700;color:#0f172a;\">" + escape(greeting) + "</p>"
                + "<p style=\"margin:0 0 20px;font-size:14px;line-height:1.65;color:#334155;\">" + escape(intro) + "</p>"
                + "<div style=\"border:1px solid #cbd5e1;border-radius:12px;overflow:hidden;background:#f8fafc;\">"
                + "<div style=\"background:#ecfdf5;padding:10px 14px;border-bottom:1px solid #cbd5e1;font-size:12px;font-weight:800;letter-spacing:0.06em;color:#065f46;text-transform:uppercase;\">"
                + escape(sectionHeading) + "</div>"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\">" + rowsHtml + "</table>"
                + "</div>"
                + "<div style=\"margin-top:24px;text-align:center;\">"
                + "<a href=\"" + escape(ctaUrl) + "\" style=\"display:inline-block;padding:12px 26px;background:#059669;color:#ffffff;text-decoration:none;font-size:14px;font-weight:700;border-radius:10px;\">"
                + escape(ctaLabel) + "</a></div>"
                + noticeHtml
                + "<p style=\"margin:22px 0 0;font-size:14px;font-weight:600;color:#065f46;\">" + escape(closingLine) + "</p>"
                + "</td></tr>"
                // Footer
                + "<tr><td style=\"background:#f8fafc;border-top:1px solid #e2e8f0;padding:18px 32px;text-align:center;\">"
                + "<p style=\"margin:0;font-size:12px;color:#64748b;\">" + escape(footerLine) + "</p>"
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }

    private String formatKg(BigDecimal val) {
        return val.setScale(2, RoundingMode.HALF_UP) + " kg CO2e";
    }

    private String formatPct(BigDecimal val) {
        return val.setScale(1, RoundingMode.HALF_UP) + "%";
    }

    private String formatTimestamp(OffsetDateTime timestamp) {
        OffsetDateTime effective = timestamp != null ? timestamp : OffsetDateTime.now(ZoneOffset.UTC);
        return DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm 'UTC'")
                .format(effective.withOffsetSameInstant(ZoneOffset.UTC));
    }

    private boolean hasText(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private String safeText(String s, String fallback) {
        return hasText(s) ? s.trim() : fallback;
    }

    private String escape(String text) {
        return HtmlUtils.htmlEscape(text != null ? text : "");
    }

    private String buildWelcomeEmailHtml(
            EmailTemplateLocalization.WelcomeCopy copy,
            String recipientName,
            String[][] steps,
            String[] features,
            String dashboardUrl,
            String supportUrl
    ) {
        boolean isRtl = "rtl".equalsIgnoreCase(copy.dir());
        String align = isRtl ? "right" : "left";

        StringBuilder stepsHtml = new StringBuilder();
        for (String[] step : steps) {
            stepsHtml.append("<div style=\"margin:0 0 10px;padding:12px 14px;background:#f8fafc;border:1px solid #e2e8f0;border-radius:10px;text-align:")
                    .append(align).append(";\">")
                    .append("<div style=\"font-size:13px;font-weight:800;color:#065f46;margin:0 0 4px;\">")
                    .append(escape(step[0])).append("</div>")
                    .append("<div style=\"font-size:13px;line-height:1.55;color:#475569;margin:0;\">")
                    .append(escape(step[1])).append("</div>")
                    .append("</div>");
        }

        StringBuilder featuresHtml = new StringBuilder();
        featuresHtml.append("<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\">");
        for (int i = 0; i < features.length; i += 2) {
            featuresHtml.append("<tr>");
            featuresHtml.append("<td width=\"50%\" valign=\"top\" style=\"padding:5px;\">")
                    .append("<div style=\"padding:11px 12px;background:#ecfdf5;border:1px solid #a7f3d0;border-radius:10px;font-size:13px;font-weight:700;color:#065f46;text-align:")
                    .append(align).append(";\">&#10003;&nbsp;").append(escape(features[i])).append("</div></td>");
            if (i + 1 < features.length) {
                featuresHtml.append("<td width=\"50%\" valign=\"top\" style=\"padding:5px;\">")
                        .append("<div style=\"padding:11px 12px;background:#ecfdf5;border:1px solid #a7f3d0;border-radius:10px;font-size:13px;font-weight:700;color:#065f46;text-align:")
                        .append(align).append(";\">&#10003;&nbsp;").append(escape(features[i + 1])).append("</div></td>");
            } else {
                featuresHtml.append("<td width=\"50%\" style=\"padding:5px;\"></td>");
            }
            featuresHtml.append("</tr>");
        }
        featuresHtml.append("</table>");

        return "<!DOCTYPE html>"
                + "<html dir=\"" + escape(copy.dir()) + "\">"
                + "<head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1.0\"></head>"
                + "<body style=\"margin:0;padding:0;background-color:#f1f5f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"background-color:#f1f5f9;padding:24px 12px;\">"
                + "<tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"600\" cellspacing=\"0\" cellpadding=\"0\" dir=\"" + escape(copy.dir()) + "\" "
                + "style=\"max-width:600px;width:100%;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #e2e8f0;box-shadow:0 4px 18px rgba(15,23,42,0.06);\">"
                + "<tr><td style=\"background:linear-gradient(135deg,#062c21 0%,#0b3d2e 55%,#047857 100%);padding:28px 32px;text-align:" + align + ";\">"
                + "<table role=\"presentation\" cellspacing=\"0\" cellpadding=\"0\"><tr>"
                + "<td style=\"vertical-align:middle;\"><div style=\"width:40px;height:40px;border-radius:10px;background:#10b981;color:#ffffff;font-weight:800;font-size:19px;line-height:40px;text-align:center;\">C</div></td>"
                + "<td style=\"padding-" + (isRtl ? "right" : "left") + ":12px;vertical-align:middle;\">"
                + "<div style=\"font-size:18px;font-weight:800;color:#ffffff;letter-spacing:-0.01em;\">Carbon Tracker</div>"
                + "<div style=\"font-size:11px;font-weight:700;color:#a7f3d0;letter-spacing:0.05em;text-transform:uppercase;\">" + escape(copy.badge()) + "</div>"
                + "</td></tr></table>"
                + "<h1 style=\"margin:20px 0 0;font-size:24px;line-height:1.3;font-weight:800;color:#ffffff;\">" + escape(copy.headline()) + "</h1>"
                + "</td></tr>"
                + "<tr><td style=\"padding:28px 32px;text-align:" + align + ";color:#1e293b;\">"
                + "<p style=\"margin:0 0 12px;font-size:16px;font-weight:700;color:#0f172a;\">" + escape(String.format(copy.greeting(), recipientName)) + "</p>"
                + "<p style=\"margin:0 0 10px;font-size:14px;line-height:1.65;color:#334155;\">" + escape(copy.welcomeLine1()) + "</p>"
                + "<p style=\"margin:0 0 22px;font-size:14px;line-height:1.65;color:#334155;\">" + escape(copy.welcomeLine2()) + "</p>"
                + "<div style=\"margin:0 0 22px;padding:18px;border:1px solid #cbd5e1;border-radius:12px;background:#ffffff;\">"
                + "<div style=\"margin:0 0 12px;font-size:12px;font-weight:800;letter-spacing:0.06em;color:#065f46;text-transform:uppercase;\">" + escape(copy.gettingStartedHeading()) + "</div>"
                + stepsHtml
                + "</div>"
                + "<div style=\"margin:0 0 22px;padding:18px;border:1px solid #cbd5e1;border-radius:12px;background:#f8fafc;\">"
                + "<div style=\"margin:0 0 10px;font-size:12px;font-weight:800;letter-spacing:0.06em;color:#065f46;text-transform:uppercase;\">" + escape(copy.featuresHeading()) + "</div>"
                + featuresHtml
                + "</div>"
                + "<div style=\"margin:24px 0;text-align:center;\">"
                + "<a href=\"" + escape(dashboardUrl) + "\" style=\"display:inline-block;padding:14px 30px;background:#059669;color:#ffffff;text-decoration:none;font-size:15px;font-weight:700;border-radius:10px;\">"
                + escape(copy.ctaButton()) + "</a></div>"
                + "<div style=\"margin:0 0 20px;padding:16px 18px;background:linear-gradient(135deg,#ecfdf5 0%,#d1fae5 100%);border:1px solid #6ee7b7;border-radius:12px;text-align:center;\">"
                + "<p style=\"margin:0 0 6px;font-size:15px;font-weight:800;color:#065f46;\">" + escape(copy.mottoLine1()) + "</p>"
                + "<p style=\"margin:0;font-size:13px;color:#047857;line-height:1.5;\">" + escape(copy.mottoLine2()) + "</p>"
                + "</div>"
                + "<p style=\"margin:0 0 4px;font-size:14px;color:#334155;\">" + escape(copy.closingGreeting()) + "</p>"
                + "<p style=\"margin:0 0 16px;font-size:14px;font-weight:700;color:#065f46;\">" + escape(copy.closingTeam()) + "</p>"
                + "<p style=\"margin:0;font-size:13px;color:#475569;\"><a href=\"" + escape(supportUrl) + "\" style=\"color:#059669;font-weight:600;text-decoration:underline;\">"
                + escape(copy.supportLinkLabel()) + "</a></p>"
                + "</td></tr>"
                + "<tr><td style=\"background:#f8fafc;border-top:1px solid #e2e8f0;padding:18px 32px;text-align:center;\">"
                + "<p style=\"margin:0;font-size:12px;color:#64748b;\">" + escape(copy.footerText()) + "</p>"
                + "</td></tr>"
                + "</table></td></tr></table></body></html>";
    }
}
