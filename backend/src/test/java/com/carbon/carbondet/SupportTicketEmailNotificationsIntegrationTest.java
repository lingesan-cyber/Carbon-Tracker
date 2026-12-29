package com.carbon.carbondet;

import com.carbon.carbondet.dto.SupportTicketCreateRequest;
import com.carbon.carbondet.dto.SupportTicketReplyRequest;
import com.carbon.carbondet.dto.SupportTicketStatusUpdateRequest;
import com.carbon.carbondet.entity.SupportTicket;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.enums.TicketCategory;
import com.carbon.carbondet.enums.TicketPriority;
import com.carbon.carbondet.enums.TicketStatus;
import com.carbon.carbondet.repository.GoalNotificationRepository;
import com.carbon.carbondet.repository.SupportTicketRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.EmailTemplateLocalization;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Address;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class SupportTicketEmailNotificationsIntegrationTest extends AbstractIntegrationTest {

    record CapturedMimeEmail(List<String> to, String subject, String bodyContent) {}

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SupportTicketRepository ticketRepository;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private EmailService emailService;

    @MockitoBean
    private JavaMailSender mailSender;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private User userA;
    private User userB;
    private User adminUser;
    private String tokenUserA;
    private String tokenUserB;
    private String tokenAdmin;

    private List<CapturedMimeEmail> sentMimeEmails;
    private List<SimpleMailMessage> sentSimpleEmails;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        reset(mailSender);
        sentMimeEmails = new ArrayList<>();
        sentSimpleEmails = new ArrayList<>();

        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            mm.saveChanges();
            Address[] rcpts = mm.getAllRecipients();
            List<String> toList = rcpts == null ? List.of() : Arrays.stream(rcpts).map(Address::toString).toList();
            StringBuilder sb = new StringBuilder();
            collectMimeParts(mm.getContent(), sb);
            sentMimeEmails.add(new CapturedMimeEmail(toList, mm.getSubject(), sb.toString()));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        doAnswer(inv -> {
            SimpleMailMessage sm = inv.getArgument(0);
            sentSimpleEmails.add(sm);
            return null;
        }).when(mailSender).send(any(SimpleMailMessage.class));

        notificationRepository.deleteAll();
        ticketRepository.deleteAll();

        userA = getOrCreateUser("support_email_a@example.com", "Alice Owner", Role.USER);
        userB = getOrCreateUser("support_email_b@example.com", "Bob Other", Role.USER);
        adminUser = getOrCreateUser("support_email_admin@example.com", "Support Admin", Role.ADMIN);

        tokenUserA = jwtService.generateToken(userA.getEmail(), userA.getId());
        tokenUserB = jwtService.generateToken(userB.getEmail(), userB.getId());
        tokenAdmin = jwtService.generateToken(adminUser.getEmail(), adminUser.getId());
    }

    private User getOrCreateUser(String email, String name, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvwxyz123456");
            u.setRole(role);
            u.setActive(true);
            return userRepository.save(u);
        });
    }

    private void collectMimeParts(Object content, StringBuilder sb) throws Exception {
        if (content == null) return;
        if (content instanceof String s) {
            sb.append(s).append("\n");
        } else if (content instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                collectMimeParts(mp.getBodyPart(i).getContent(), sb);
            }
        } else if (content instanceof jakarta.mail.Part part) {
            collectMimeParts(part.getContent(), sb);
        }
    }

    private JsonNode createTicketAs(String token, String subject, TicketCategory category, String description) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/support/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketCreateRequest(subject, category, TicketPriority.HIGH, description)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    @Test
    @DisplayName("Test 1: Submitting a ticket sends confirmation email with ticket details to ticket owner only")
    void test1_ticketSubmissionSendsConfirmationEmail() throws Exception {
        JsonNode created = createTicketAs(
                tokenUserA,
                "CO2 calculator rounding discrepancy",
                TicketCategory.CARBON_TRACKING,
                "Monthly emission summary shows slight rounding offset."
        );
        String ticketNumber = created.get("ticketNumber").asText();

        List<CapturedMimeEmail> ownerMails = sentMimeEmails.stream()
                .filter(m -> m.to().contains("support_email_a@example.com"))
                .toList();
        assertThat(ownerMails).hasSize(1);
        CapturedMimeEmail mail = ownerMails.get(0);
        assertThat(mail.to()).containsExactly("support_email_a@example.com");
        assertThat(mail.subject()).contains(ticketNumber);
        assertThat(mail.bodyContent()).contains(ticketNumber);
        assertThat(mail.bodyContent()).contains("CO2 calculator rounding discrepancy");
        assertThat(mail.bodyContent()).contains(TicketCategory.CARBON_TRACKING.getDisplayName());
        assertThat(mail.bodyContent()).contains("OPEN");
        assertThat(mail.bodyContent()).contains("review it shortly");
        assertThat(mail.bodyContent()).contains("/support?ticket=" + ticketNumber + "&mode=individual");
        assertThat(mail.bodyContent()).doesNotContain("/admin/support", "/admin/dashboard");
        // Other users never receive ticket owner confirmation; admin receives only admin alerts pointing to /admin/support
        assertThat(sentMimeEmails).noneMatch(m -> m.to().contains("support_email_b@example.com"));
        List<CapturedMimeEmail> adminAlerts = sentMimeEmails.stream()
                .filter(m -> !m.to().contains("support_email_a@example.com"))
                .toList();
        assertThat(adminAlerts).isNotEmpty();
        assertThat(adminAlerts).anyMatch(m -> m.to().contains("support_email_admin@example.com")
                && m.bodyContent().contains("/admin/support")
                && m.bodyContent().contains(ticketNumber));
    }

    @Test
    @DisplayName("Test 2 & Test 3: Transition to IN_PROGRESS sends single email; repeated IN_PROGRESS status update does not duplicate")
    void test2AndTest3_inProgressNotificationAndNoDuplicates() throws Exception {
        JsonNode created = createTicketAs(
                tokenUserA,
                "Dashboard filter reset",
                TicketCategory.DASHBOARD_ANALYTICS,
                "Filter resets when switching views."
        );
        long ticketId = created.get("id").asLong();
        String ticketNumber = created.get("ticketNumber").asText();
        sentMimeEmails.clear();

        // Test 2: OPEN -> IN_PROGRESS triggers email to ticket owner only
        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.IN_PROGRESS, null, "Starting investigation")))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        List<CapturedMimeEmail> ownerInProgressMails = sentMimeEmails.stream()
                .filter(m -> m.to().contains("support_email_a@example.com"))
                .toList();
        assertThat(ownerInProgressMails).hasSize(1);
        CapturedMimeEmail inProgressMail = ownerInProgressMails.get(0);
        assertThat(inProgressMail.to()).containsExactly("support_email_a@example.com");
        assertThat(inProgressMail.subject()).contains(ticketNumber);
        assertThat(inProgressMail.bodyContent()).contains("Dashboard filter reset");
        assertThat(inProgressMail.bodyContent()).contains("IN PROGRESS");
        assertThat(inProgressMail.bodyContent()).contains("started working on your support ticket");
        assertThat(inProgressMail.bodyContent()).contains("/support?ticket=" + ticketNumber + "&mode=individual");
        assertThat(inProgressMail.bodyContent()).doesNotContain("/admin/support", "/admin/dashboard");
        assertThat(inProgressMail.to()).doesNotContain("support_email_admin@example.com", "support_email_b@example.com");
        assertThat(sentMimeEmails).noneMatch(m -> m.to().contains("support_email_b@example.com"));
        assertThat(sentMimeEmails.stream().filter(m -> !m.to().contains("support_email_a@example.com")).toList())
                .allSatisfy(m -> assertThat(m.bodyContent()).contains("/admin/support"));

        // Test 3: Updating an already IN_PROGRESS ticket without changing status sends NO duplicate email
        sentMimeEmails.clear();
        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.IN_PROGRESS, null, "Adding internal status note")))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        assertThat(sentMimeEmails).isEmpty();
    }

    @Test
    @DisplayName("Test 4, Test 5 & Test 6: Admin reply emails escaped content to ticket owner only; user reply sends zero email")
    void test4Test5Test6_adminReplyEmailIsolationEscapingAndNoUserReplyEmail() throws Exception {
        JsonNode createdA = createTicketAs(
                tokenUserA,
                "Export button issue",
                TicketCategory.TECHNICAL_ISSUE,
                "Cannot export CSV."
        );
        long ticketAId = createdA.get("id").asLong();
        String ticketANumber = createdA.get("ticketNumber").asText();
        sentMimeEmails.clear();

        // Test 5: User A sends a reply -> NO user email sent to User A or User B; admin receives admin alert only
        mockMvc.perform(post("/api/support/tickets/" + ticketAId + "/replies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketReplyRequest("Happens on Chrome 130.", false)))
                        .header("Authorization", "Bearer " + tokenUserA))
                .andExpect(status().isCreated());

        assertThat(sentMimeEmails).noneMatch(m -> m.to().contains("support_email_a@example.com")
                || m.to().contains("support_email_b@example.com"));
        assertThat(sentMimeEmails).anyMatch(m -> m.to().contains("support_email_admin@example.com")
                && m.bodyContent().contains("/admin/support")
                && m.bodyContent().contains(ticketANumber));
        sentMimeEmails.clear();

        // Test 4 & Test 6: Admin sends reply on User A's ticket with HTML characters -> escaped safely, sent ONLY to User A
        String adminReplyText = "Please clear cache & test again <script>alert('xss')</script>.";
        mockMvc.perform(post("/api/admin/support/tickets/" + ticketAId + "/reply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketReplyRequest(adminReplyText, false)))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isCreated());

        assertThat(sentMimeEmails).hasSize(1);
        CapturedMimeEmail replyMail = sentMimeEmails.get(0);
        assertThat(replyMail.to()).containsExactly("support_email_a@example.com");
        assertThat(replyMail.to()).doesNotContain("support_email_b@example.com", "support_email_admin@example.com");
        assertThat(replyMail.subject()).contains(ticketANumber);
        assertThat(replyMail.bodyContent()).contains("Export button issue");
        assertThat(replyMail.bodyContent()).contains("posted a new reply");
        assertThat(replyMail.bodyContent()).contains("Please sign in to Carbon Tracker");
        // Verify HTML content is escaped safely in HTML output
        assertThat(replyMail.bodyContent()).contains("&lt;script&gt;alert(&#39;xss&#39;)&lt;/script&gt;");
        assertThat(replyMail.bodyContent()).contains("/support?ticket=" + ticketANumber + "&mode=individual");
        assertThat(replyMail.bodyContent()).doesNotContain("/admin/support", "/admin/dashboard");
    }

    @Test
    @DisplayName("Test 7: Resolving ticket sends branded HTML MIME email with escaped resolution notes and plain-text fallback")
    void test7_resolvedEmailPreservedUnchanged() throws Exception {
        JsonNode created = createTicketAs(
                tokenUserA,
                "Goal target mismatch & <check>",
                TicketCategory.GOALS_ACHIEVEMENTS,
                "Target percentage rounded oddly."
        );
        long ticketId = created.get("id").asLong();
        String ticketNumber = created.get("ticketNumber").asText();
        sentMimeEmails.clear();
        sentSimpleEmails.clear();

        String resolutionMsg = "Resolved rounding calculation in goal service <b>v2</b>.";
        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.RESOLVED, resolutionMsg, null)))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // Sends a single HTML + plain-text MIME email to ticket owner with preserved subject and recipient
        List<CapturedMimeEmail> ownerResolvedMails = sentMimeEmails.stream()
                .filter(m -> m.to().contains("support_email_a@example.com"))
                .toList();
        assertThat(ownerResolvedMails).hasSize(1);
        CapturedMimeEmail resolvedEmail = ownerResolvedMails.get(0);
        assertThat(sentMimeEmails).noneMatch(m -> m.to().contains("support_email_b@example.com"));
        assertThat(sentMimeEmails.stream().filter(m -> !m.to().contains("support_email_a@example.com")).toList())
                .allSatisfy(m -> assertThat(m.bodyContent()).contains("/admin/support"));
        assertThat(resolvedEmail.to()).containsExactly("support_email_a@example.com");
        assertThat(resolvedEmail.subject()).isEqualTo("Carbon Tracker Support Ticket Resolved [" + ticketNumber + "]");
        assertThat(resolvedEmail.bodyContent()).contains("<!DOCTYPE html>");
        assertThat(resolvedEmail.bodyContent()).contains("Support Ticket Resolved");
        assertThat(resolvedEmail.bodyContent()).contains("Hello Alice Owner,");
        assertThat(resolvedEmail.bodyContent()).contains("Your support ticket has been successfully resolved.");
        assertThat(resolvedEmail.bodyContent()).contains(ticketNumber);
        assertThat(resolvedEmail.bodyContent()).contains("RESOLVED");
        assertThat(resolvedEmail.bodyContent()).contains("Resolved Date &amp; Time");
        assertThat(resolvedEmail.bodyContent()).contains("Resolution Details");
        assertThat(resolvedEmail.bodyContent()).contains("&lt;b&gt;v2&lt;/b&gt;");
        assertThat(resolvedEmail.bodyContent()).contains("Open Customer Support");
        assertThat(resolvedEmail.bodyContent()).contains("/support?ticket=" + ticketNumber + "&mode=individual");
        assertThat(resolvedEmail.bodyContent()).doesNotContain("/admin/support", "/admin/dashboard");
        assertThat(resolvedEmail.bodyContent()).contains("Best regards, Carbon Tracker Support Team.");
        assertThat(sentSimpleEmails).isEmpty();
    }

    @Test
    @DisplayName("Test 8: SMTP failure does not roll back ticket creation, IN_PROGRESS update, or Admin reply")
    void test8_smtpFailureDoesNotFailOrRollbackTicketOperations() throws Exception {
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(any(MimeMessage.class));
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(any(SimpleMailMessage.class));

        // 1. Ticket creation succeeds even when SMTP throws
        JsonNode created = createTicketAs(
                tokenUserA,
                "Offline SMTP resilience check",
                TicketCategory.GENERAL_QUERY,
                "Ensure DB commit survives mail exception."
        );
        long ticketId = created.get("id").asLong();

        // 2. Status update to IN_PROGRESS succeeds cleanly
        mockMvc.perform(patch("/api/admin/support/tickets/" + ticketId + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketStatusUpdateRequest(TicketStatus.IN_PROGRESS, null, "Investigating")))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // 3. Admin reply succeeds cleanly
        mockMvc.perform(post("/api/admin/support/tickets/" + ticketId + "/reply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SupportTicketReplyRequest("We persisted this reply despite SMTP outage.", false)))
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replies.length()").value(1));

        SupportTicket persisted = ticketRepository.findById(ticketId).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(persisted.getAdminResponse()).isEqualTo("We persisted this reply despite SMTP outage.");
    }

    @Test
    @DisplayName("All 12 languages render support email templates cleanly including Urdu RTL")
    void allTwelveLanguagesRenderSupportEmailTemplates() {
        List<String> languages = List.of("en", "ta", "hi", "te", "ml", "kn", "bn", "mr", "gu", "pa", "ur", "or");
        for (String lang : languages) {
            EmailTemplateLocalization.SupportCopy copy = EmailTemplateLocalization.getSupportCopy(lang);
            assertThat(copy.submittedSubjectTemplate()).isNotBlank();
            assertThat(copy.inProgressSubjectTemplate()).isNotBlank();
            assertThat(copy.adminReplySubjectTemplate()).isNotBlank();

            boolean sent = emailService.sendSupportTicketSubmittedEmail(new EmailService.SupportTicketSubmittedEmailData(
                    "lang-" + lang + "@example.com",
                    "Test User",
                    "CT-2026-LANG01",
                    "Localization Check",
                    "General Query",
                    null,
                    lang
            ));
            assertThat(sent).isTrue();
        }
        assertThat(sentMimeEmails).hasSize(12);
        assertThat(sentMimeEmails.stream().anyMatch(m -> m.bodyContent().contains("dir=\"rtl\""))).isTrue();
    }
}
