package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.*;
import com.carbon.carbondet.enums.*;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.event.OrganizationVerificationApprovedEvent;
import com.carbon.carbondet.event.OrganizationVerificationRejectedEvent;
import com.carbon.carbondet.listener.AdminEmailNotificationListener;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.security.JwtService;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminEmailNotificationSystemTest {

    @Mock private UserRepository userRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private OrganizationEmployeeRepository employeeRepository;
    @Mock private OrganizationDocumentRepository documentRepository;
    @Mock private OrganizationVerificationHistoryRepository verificationHistoryRepository;
    @Mock private SupportTicketRepository ticketRepository;
    @Mock private SupportTicketReplyRepository replyRepository;
    @Mock private SupportTicketHistoryRepository ticketHistoryRepository;
    @Mock private GoalNotificationRepository notificationRepository;
    @Mock private ActivityLogRepository activityLogRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private OrganizationAuthService organizationAuthService;
    @Mock private OrganizationDocumentStorageService documentStorageService;
    @Mock private OrganizationAuditService auditService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private JavaMailSender mailSender;

    private User admin;
    private User optedOutAdmin;
    private User user;
    private Organization org;

    @BeforeEach
    void setUp() {
        admin = new User();
        admin.setId(1L);
        admin.setName("Primary Admin");
        admin.setEmail("admin@carbon.local");
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setAdminEmailNotifications(true);
        admin.setAdminOrgVerificationNotifications(true);
        admin.setAdminSupportTicketNotifications(true);

        optedOutAdmin = new User();
        optedOutAdmin.setId(2L);
        optedOutAdmin.setName("Muted Admin");
        optedOutAdmin.setEmail("muted@carbon.local");
        optedOutAdmin.setRole(Role.ADMIN);
        optedOutAdmin.setActive(true);
        optedOutAdmin.setAdminEmailNotifications(false);

        user = new User();
        user.setId(10L);
        user.setName("Alice User");
        user.setEmail("alice@example.com");
        user.setRole(Role.USER);
        user.setActive(true);

        org = new Organization();
        org.setId(100L);
        org.setOrganizationName("EcoCorp");
        org.setEmail("eco@corp.com");
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setVerificationStatus(OrganizationVerificationStatus.PENDING);
    }

    @Test
    void newUserRegistrationPublishesAdminEmailWithoutLeakingPassword() {
        AuthService authService = new AuthService(
                userRepository, passwordEncoder, jwtService, null, employeeRepository, organizationRepository, eventPublisher);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(organizationRepository.existsByEmailIgnoreCase("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("SecretPass123!")).thenReturn("HASH");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(10L);
            return u;
        });

        RegisterRequest req = new RegisterRequest();
        req.setName("Alice User");
        req.setEmail("alice@example.com");
        req.setPassword("SecretPass123!");
        authService.register(req);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(captor.capture());
        AdminEmailNotificationEvent evt = findAdminEvent(captor.getAllValues(), "ADMIN_USER_REGISTERED");
        assertThat(evt).isNotNull();
        assertThat(evt.details()).containsEntry("User Email", "alice@example.com");
        assertThat(evt.details().values().toString()).doesNotContain("SecretPass123!").doesNotContain("HASH");
        assertThat(evt.ctaPath()).isEqualTo("/admin/users");
    }

    @Test
    void simpleOrganizationRegistrationPublishesAdminOrgRegisteredEvent() {
        OrganizationAuthService service = new OrganizationAuthService(
                organizationRepository, employeeRepository, userRepository, passwordEncoder, jwtService, auditService, eventPublisher);
        when(organizationRepository.existsByEmailIgnoreCase("eco@corp.com")).thenReturn(false);
        when(userRepository.existsByEmail("eco@corp.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("HASH");
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> {
            Organization o = inv.getArgument(0);
            o.setId(100L);
            return o;
        });

        service.register(new OrganizationRegisterRequest("EcoCorp", "eco@corp.com", "Password123!"));

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(captor.capture());
        AdminEmailNotificationEvent evt = findAdminEvent(captor.getAllValues(), "ADMIN_ORG_REGISTERED");
        assertThat(evt).isNotNull();
        assertThat(evt.details()).containsEntry("Organization Name", "EcoCorp");
        assertThat(evt.ctaPath()).contains("/admin/organization-verification/100");
    }

    @Test
    void organizationApprovalAndRejectionNotifyBothOrgAndAdminWithoutBreakingExistingEvents() {
        AdminOrganizationVerificationService service = new AdminOrganizationVerificationService(
                organizationRepository, documentRepository, verificationHistoryRepository,
                documentStorageService, auditService, userRepository, eventPublisher);
        when(userRepository.findByEmail("admin@carbon.local")).thenReturn(Optional.of(admin));
        when(organizationRepository.findById(100L)).thenReturn(Optional.of(org));
        when(organizationRepository.saveAndFlush(any(Organization.class))).thenAnswer(inv -> inv.getArgument(0));
        when(documentRepository.findAllByOrganizationIdOrderByUploadedAtAscIdAsc(100L)).thenReturn(List.of());
        when(verificationHistoryRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(100L)).thenReturn(List.of());

        service.approveApplication(100L, "admin@carbon.local");

        ArgumentCaptor<Object> approveCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeast(2)).publishEvent(approveCaptor.capture());
        assertThat(approveCaptor.getAllValues()).anyMatch(e -> e instanceof OrganizationVerificationApprovedEvent);
        assertThat(findAdminEvent(approveCaptor.getAllValues(), "ADMIN_ORG_VERIFICATION_APPROVED")).isNotNull();

        // Reset to PENDING for rejection test
        org.setVerificationStatus(OrganizationVerificationStatus.PENDING);
        clearInvocations(eventPublisher);

        service.rejectApplication(100L, "Invalid tax document", "admin@carbon.local");

        ArgumentCaptor<Object> rejectCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeast(2)).publishEvent(rejectCaptor.capture());
        assertThat(rejectCaptor.getAllValues()).anyMatch(e -> e instanceof OrganizationVerificationRejectedEvent);
        AdminEmailNotificationEvent rejEvt = findAdminEvent(rejectCaptor.getAllValues(), "ADMIN_ORG_VERIFICATION_REJECTED");
        assertThat(rejEvt).isNotNull();
        assertThat(rejEvt.details()).containsEntry("Rejection Reason", "Invalid tax document");
    }

    @Test
    void supportTicketCreationHighPriorityAndUserReplyPublishAdminEmails() {
        SupportTicketService service = new SupportTicketService(
                ticketRepository, replyRepository, ticketHistoryRepository,
                userRepository, notificationRepository, null, eventPublisher);

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByRoleAndActiveTrue(Role.ADMIN)).thenReturn(List.of(admin));
        when(ticketRepository.existsByTicketNumber(any())).thenReturn(false);
        when(ticketRepository.save(any(SupportTicket.class))).thenAnswer(inv -> {
            SupportTicket t = inv.getArgument(0);
            if (t.getId() == null) t.setId(55L);
            if (t.getCreatedAt() == null) t.setCreatedAt(OffsetDateTime.now());
            return t;
        });

        service.createTicket("alice@example.com", "Server outage", TicketCategory.TECHNICAL_ISSUE,
                TicketPriority.HIGH, "Cannot log activities", null);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(captor.capture());
        AdminEmailNotificationEvent highEvt = findAdminEvent(captor.getAllValues(), "ADMIN_SUPPORT_TICKET_HIGH_PRIORITY");
        assertThat(highEvt).isNotNull();
        assertThat(highEvt.severity()).isEqualTo(AdminEmailNotificationEvent.Severity.CRITICAL);
        assertThat(highEvt.details()).containsEntry("Priority", "HIGH")
                .containsEntry("Sender Email", "alice@example.com");
        assertThat(highEvt.ctaPath()).isEqualTo("/admin/support");

        // User reply test
        clearInvocations(eventPublisher);
        SupportTicket existing = new SupportTicket();
        existing.setId(55L);
        existing.setTicketNumber("CT-2026-ABC123");
        existing.setUser(user);
        existing.setSubject("Server outage");
        existing.setCategory(TicketCategory.TECHNICAL_ISSUE);
        existing.setPriority(TicketPriority.HIGH);
        existing.setStatus(TicketStatus.OPEN);
        when(ticketRepository.findByIdWithUsers(55L)).thenReturn(Optional.of(existing));
        when(replyRepository.save(any(SupportTicketReply.class))).thenAnswer(inv -> {
            SupportTicketReply r = inv.getArgument(0);
            r.setId(9L);
            r.setCreatedAt(OffsetDateTime.now());
            return r;
        });

        service.addUserReply("alice@example.com", 55L, new SupportTicketReplyRequest("Any update on this?", false));

        ArgumentCaptor<Object> replyCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(replyCaptor.capture());
        AdminEmailNotificationEvent replyEvt = findAdminEvent(replyCaptor.getAllValues(), "ADMIN_SUPPORT_USER_REPLY");
        assertThat(replyEvt).isNotNull();
        assertThat(replyEvt.details()).containsEntry("Ticket ID", "CT-2026-ABC123");
    }

    @Test
    void employeeJoinAndRemovalNotifyAdminWithoutLeakingTemporaryPassword() {
        OrganizationEmployeeService service = new OrganizationEmployeeService(
                organizationAuthService, employeeRepository, organizationRepository,
                userRepository, activityLogRepository, passwordEncoder, null, eventPublisher, auditService);
        when(organizationAuthService.getCurrentOrganization("eco@corp.com")).thenReturn(org);
        when(userRepository.existsByEmail("emp@corp.com")).thenReturn(false);
        when(organizationRepository.existsByEmailIgnoreCase("emp@corp.com")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("HASH");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(77L);
            return u;
        });
        when(employeeRepository.save(any(OrganizationEmployee.class))).thenAnswer(inv -> {
            OrganizationEmployee oe = inv.getArgument(0);
            oe.setId(88L);
            return oe;
        });

        service.createEmployee("eco@corp.com", new OrganizationEmployeeCreateRequest(
                "Eve Emp", "emp@corp.com", "Ops", "Analyst", "E-01", "Mumbai", "India", "en"));

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(captor.capture());
        AdminEmailNotificationEvent joinEvt = findAdminEvent(captor.getAllValues(), "ADMIN_ORG_EMPLOYEE_ADDED");
        assertThat(joinEvt).isNotNull();
        assertThat(joinEvt.details()).containsEntry("Employee Email", "emp@corp.com")
                .doesNotContainKey("Temporary Password");

        // Removal
        clearInvocations(eventPublisher);
        User empUser = new User();
        empUser.setId(77L);
        empUser.setName("Eve Emp");
        empUser.setEmail("emp@corp.com");
        OrganizationEmployee assoc = new OrganizationEmployee();
        assoc.setId(88L);
        assoc.setOrganization(org);
        assoc.setUser(empUser);
        when(employeeRepository.findByIdAndOrganizationId(88L, 100L)).thenReturn(Optional.of(assoc));

        service.removeEmployeeFromOrganization("eco@corp.com", 88L);

        ArgumentCaptor<Object> remCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(remCaptor.capture());
        AdminEmailNotificationEvent remEvt = findAdminEvent(remCaptor.getAllValues(), "ADMIN_ORG_EMPLOYEE_REMOVED");
        assertThat(remEvt).isNotNull();
        assertThat(remEvt.details()).containsEntry("Employee Email", "emp@corp.com");
    }

    @Test
    void recipientResolverSupportsMultipleAdminsRespectsOptOutAndAllowsSystemAlerts() {
        when(userRepository.findByRoleAndActiveTrue(Role.ADMIN)).thenReturn(List.of(admin, optedOutAdmin));
        AdminRecipientResolver resolver = new AdminRecipientResolver(userRepository);
        ReflectionTestUtils.setField(resolver, "configuredNotificationEmails", "ops@carbon.local, muted@carbon.local, admin@carbon.local");
        ReflectionTestUtils.setField(resolver, "configuredAdminEmail", "superadmin@carbon.local");

        List<String> supportRecipients = resolver.resolveRecipients("SUPPORT");
        assertThat(supportRecipients).containsExactly("admin@carbon.local", "ops@carbon.local", "superadmin@carbon.local");

        // SYSTEM/SECURITY alerts include even opted-out active admin
        List<String> systemRecipients = resolver.resolveRecipients("SYSTEM");
        assertThat(systemRecipients).contains("admin@carbon.local", "muted@carbon.local", "ops@carbon.local", "superadmin@carbon.local");
    }

    @Test
    void listenerDeduplicatesEventsAndSwallowsSmtpFailuresGracefully() {
        AdminRecipientResolver resolver = mock(AdminRecipientResolver.class);
        EmailService mockEmail = mock(EmailService.class);
        AdminEmailNotificationListener listener = new AdminEmailNotificationListener(resolver, mockEmail, null);
        ReflectionTestUtils.setField(listener, "asyncEnabled", false);

        when(resolver.resolveRecipients("USERS")).thenReturn(List.of("admin@carbon.local"));
        when(mockEmail.sendAdminAlertEmail(any())).thenThrow(new MailSendException("SMTP down"));

        AdminEmailNotificationEvent event = new AdminEmailNotificationEvent(
                "ADMIN_USER_REGISTERED", "USERS", AdminEmailNotificationEvent.Severity.INFO,
                "dup-key-123", "New User", "New User Created", "Desc",
                Map.of("User Email", "a@b.com"), "View", "/admin/users", null, OffsetDateTime.now());

        // First call: SMTP throws, listener catches gracefully
        assertThatCode(() -> listener.onAdminEmailNotification(event)).doesNotThrowAnyException();
        // Second call with same dedupKey: suppressed completely
        assertThatCode(() -> listener.onAdminEmailNotification(event)).doesNotThrowAnyException();

        verify(mockEmail, times(1)).sendAdminAlertEmail(any());
    }

    @Test
    void emailServiceBuildsAndSendsBrandedAdminHtmlAlert() throws Exception {
        EmailService emailService = new EmailService(mailSender);
        ReflectionTestUtils.setField(emailService, "fromAddress", "noreply@carbon.local");
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://carbontracker.example");
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));

        boolean sent = emailService.sendAdminAlertEmail(new EmailService.AdminAlertEmailData(
                "admin@carbon.local",
                "ADMIN_SUPPORT_TICKET_HIGH_PRIORITY",
                "CRITICAL",
                "[HIGH PRIORITY] New Ticket [CT-2026-XYZ]",
                "High-Priority Support Ticket Raised",
                "Urgent assistance requested.",
                Map.of("Ticket ID", "CT-2026-XYZ", "Priority", "HIGH"),
                "Open Admin Support Center",
                "/admin/support",
                "Prompt review required.",
                OffsetDateTime.now()
        ));

        assertThat(sent).isTrue();
        ArgumentCaptor<MimeMessage> msgCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(msgCaptor.capture());
        assertThat(msgCaptor.getValue().getSubject()).contains("CT-2026-XYZ");
    }

    @Test
    void adminAlertEmailCtaUrlsAlwaysUseAdminPortalAndStripTrailingSlash() throws Exception {
        EmailService emailService = new EmailService(mailSender);
        ReflectionTestUtils.setField(emailService, "fromAddress", "noreply@carbon.local");
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://carbontracker.example/");
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage((Session) null));

        // 1. Support ticket CTA -> /admin/support (no double slash)
        emailService.sendAdminAlertEmail(new EmailService.AdminAlertEmailData(
                "admin@carbon.local", "ADMIN_SUPPORT_TICKET_CREATED", "INFO",
                "Ticket", "New Ticket", "Desc", Map.of("Ticket ID", "CT-1"),
                "Open Admin Support Center", "/admin/support", null, OffsetDateTime.now()));
        // 2. Accidental User path -> safeguarded to /admin/dashboard
        emailService.sendAdminAlertEmail(new EmailService.AdminAlertEmailData(
                "admin@carbon.local", "ADMIN_PLATFORM_ERROR", "CRITICAL",
                "Error", "Error", "Desc", Map.of(),
                "Open Admin Dashboard", "/support", null, OffsetDateTime.now()));

        ArgumentCaptor<MimeMessage> msgCaptor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(msgCaptor.capture());
        List<MimeMessage> sent = msgCaptor.getAllValues();

        String supportHtml = extractBodyText(sent.get(0));
        assertThat(supportHtml).contains("href=\"https://carbontracker.example/admin/support\"")
                .doesNotContain("example//admin")
                .doesNotContain("href=\"https://carbontracker.example/support\"");

        String safeguardedHtml = extractBodyText(sent.get(1));
        assertThat(safeguardedHtml).contains("href=\"https://carbontracker.example/admin/dashboard\"")
                .doesNotContain("href=\"https://carbontracker.example/support\"");
    }

    private String extractBodyText(jakarta.mail.Part part) throws Exception {
        Object content = part.getContent();
        if (content instanceof String s) {
            return s;
        }
        if (content instanceof jakarta.mail.Multipart mp) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < mp.getCount(); i++) {
                sb.append(extractBodyText(mp.getBodyPart(i)));
            }
            return sb.toString();
        }
        return "";
    }

    private AdminEmailNotificationEvent findAdminEvent(List<Object> events, String type) {
        return events.stream()
                .filter(AdminEmailNotificationEvent.class::isInstance)
                .map(AdminEmailNotificationEvent.class::cast)
                .filter(e -> type.equals(e.eventType()))
                .findFirst()
                .orElse(null);
    }
}
