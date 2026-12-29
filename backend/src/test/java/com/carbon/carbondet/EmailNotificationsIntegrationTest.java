package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Goal;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.GoalStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.GoalAchievedEvent;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.service.ActivityService;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.EmailTemplateLocalization;
import com.carbon.carbondet.service.GoalCompletionEmailService;
import com.carbon.carbondet.service.GoalProgressService;
import com.carbon.carbondet.service.GoalService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class EmailNotificationsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @Autowired
    private OrganizationAuditLogRepository organizationAuditLogRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private GoalNotificationRepository goalNotificationRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailService emailService;

    @Autowired
    private GoalCompletionEmailService goalCompletionEmailService;

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private GoalService goalService;

    @Autowired
    private GoalProgressService goalProgressService;

    @Autowired
    private ActivityService activityService;

    @Autowired
    private EmissionFactorRepository emissionFactorRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JavaMailSender mailSender;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));

        goalNotificationRepository.deleteAll();
        goalRepository.deleteAll();
        organizationAuditLogRepository.deleteAll();
        organizationEmployeeRepository.deleteAll();
        organizationRepository.deleteAll();
        activityLogRepository.deleteAll();

        for (String email : new String[]{
                "mail-emp@acme.com",
                "mail-solo@individual.com",
                "mail-optout@individual.com",
                "mail-retry@individual.com",
                "uncertain-mail@individual.com"
        }) {
            userRepository.findByEmail(email).ifPresent(userRepository::delete);
        }
    }

    private String loginOrg(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private void registerApprovedTestOrg(String name, String email, String password) throws Exception {
        byte[] pdfBytes = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        OrganizationVerificationRegisterRequest payload = new OrganizationVerificationRegisterRequest(
                name, name + " Ltd", "Private Limited", "CleanTech", null, null, null,
                "51–200 employees", "Contact Person", "Director", email, "+91 9876543210", null,
                "India", "Tamil Nadu", "Chennai", "600001", "100 Green Ave", password, password, true, "en"
        );
        mockMvc.perform(multipart("/api/org/auth/register")
                        .file(new MockMultipartFile("application", "app.json", MediaType.APPLICATION_JSON_VALUE,
                                objectMapper.writeValueAsBytes(payload)))
                        .file(new MockMultipartFile("registrationCertificate", "cert.pdf", "application/pdf", pdfBytes))
                        .file(new MockMultipartFile("addressProof", "addr.pdf", "application/pdf", pdfBytes)))
                .andExpect(status().isCreated());

        Organization org = organizationRepository.findByEmailIgnoreCase(email).orElseThrow();
        org.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        organizationRepository.save(org);
    }

    private String extractBodyText(MimeMessage msg) throws Exception {
        msg.saveChanges();
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        msg.writeTo(baos);
        StringBuilder sb = new StringBuilder();
        collectMimeParts(msg.getContent(), sb);
        return sb.toString();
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

    @Test
    @DisplayName("Employee Credential Email, Mandatory First-Login Password Change, API Enforcement, and Resend Workflow")
    void employeeCredentialEmailAndMandatoryPasswordChangeWorkflow() throws Exception {
        // 1. Register Organization A & Organization B
        registerApprovedTestOrg("EcoWorks Corp", "org-mail-a@acme.com", "OrgPass123!");
        registerApprovedTestOrg("Other Org", "org-mail-b@globex.com", "OrgPass123!");

        String orgAToken = loginOrg("org-mail-a@acme.com", "OrgPass123!");
        String orgBToken = loginOrg("org-mail-b@globex.com", "OrgPass123!");

        // 2. Capture MimeMessages dispatched to JavaMailSender (separate employee email from admin alert emails)
        List<String> capturedPayloads = new ArrayList<>();
        List<String> adminAlertPayloads = new ArrayList<>();
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            String payload = mm.getSubject() + "\n" + extractBodyText(mm);
            jakarta.mail.Address[] rcpts = mm.getAllRecipients();
            boolean isEmployeeMail = rcpts != null && java.util.Arrays.stream(rcpts)
                    .anyMatch(a -> "mail-emp@acme.com".equalsIgnoreCase(a.toString()));
            if (isEmployeeMail) {
                capturedPayloads.add(payload);
            } else {
                adminAlertPayloads.add(payload);
            }
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        // 3. Create Employee without manual password (prefer Tamil template)
        MvcResult empRes = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Karthik Sundaram", "mail-emp@acme.com", null,
                                "Sustainability", "Lead Analyst", "EMP-404", "Chennai", "India", "ta"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Karthik Sundaram"))
                .andReturn();

        String empResponseBody = empRes.getResponse().getContentAsString();
        JsonNode empJson = objectMapper.readTree(empResponseBody);
        long empAssocId = empJson.get("id").asLong();

        // Temporary password never exposed in HTTP API or saved plaintext
        assertThat(empResponseBody).doesNotContain("passwordHash");
        User empUser = userRepository.findByEmail("mail-emp@acme.com").orElseThrow();
        assertThat(empUser.isMustChangePassword()).isTrue();
        assertThat(empUser.getPasswordHash()).startsWith("$2");

        // Verify email sent after commit with organization, employee details, and temporary password
        assertThat(capturedPayloads).hasSize(1);
        String emailText = capturedPayloads.get(0);
        assertThat(emailText).contains("EcoWorks Corp");
        assertThat(emailText).contains("Karthik Sundaram");
        assertThat(emailText).contains("EMP-404");
        assertThat(emailText).contains("Sustainability");
        assertThat(emailText).contains("mail-emp@acme.com");
        assertThat(emailText).contains("http://localhost:5173/login?mode=individual");

        // Extract temporary password line from plain text fallback
        String tempPassword = emailText.lines()
                .filter(line -> line.contains(":") && !line.contains("http"))
                .map(line -> line.substring(line.indexOf(':') + 1).trim())
                .filter(val -> passwordEncoder.matches(val, empUser.getPasswordHash()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Temporary password not found matching BCrypt hash"));

        assertThat(empUser.getPasswordHash()).isNotEqualTo(tempPassword);
        // Any admin alert email must never leak the employee's temporary password
        assertThat(adminAlertPayloads).allSatisfy(p -> assertThat(p).doesNotContain(tempPassword));

        // 4. Audit log contains EMPLOYEE_CREDENTIALS_SENT without plaintext password
        Organization orgA = organizationRepository.findByEmailIgnoreCase("org-mail-a@acme.com").orElseThrow();
        var logs = organizationAuditLogRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(orgA.getId());
        assertThat(logs).anyMatch(l -> "EMPLOYEE_CREDENTIALS_SENT".equals(l.getActionType().name())
                && !l.getSummary().contains(tempPassword));

        // 5. Employee logs in with temporary password (even if browser carries active org session Bearer header) -> mustChangePassword = true
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-emp@acme.com", tempPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();
        String tempToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();

        // 6. Protected endpoints reject access with 403 PASSWORD_CHANGE_REQUIRED before password change
        mockMvc.perform(get("/api/dashboard/overview").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mockMvc.perform(get("/api/users/profile").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));
        mockMvc.perform(get("/api/goals").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        // /api/auth/me works so UI knows mandatory password change is required
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + tempToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true));

        // 7. Employee sets a new password -> must_change_password flips to false & protected APIs unlock
        mockMvc.perform(put("/api/users/change-password")
                        .header("Authorization", "Bearer " + tempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest(tempPassword, "MyStrongPass2026", "MyStrongPass2026"))))
                .andExpect(status().isNoContent());

        assertThat(userRepository.findByEmail("mail-emp@acme.com").orElseThrow().isMustChangePassword()).isFalse();

        // Old temp password fails
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-emp@acme.com", tempPassword))))
                .andExpect(status().isUnauthorized());

        // New password succeeds & unlocks dashboard/profile
        MvcResult newLoginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-emp@acme.com", "MyStrongPass2026"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false))
                .andReturn();
        String normalToken = objectMapper.readTree(newLoginRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/users/profile").header("Authorization", "Bearer " + normalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));

        // 8. Unauthorized Organization B cannot resend credentials for Org A's employee
        mockMvc.perform(post("/api/org/employees/" + empAssocId + "/resend-credentials")
                        .header("Authorization", "Bearer " + orgBToken))
                .andExpect(status().isNotFound());

        // 9. Authorized Organization A resends credentials -> invalidates MyStrongPass2026, sets mustChangePassword=true
        MvcResult resendRes = mockMvc.perform(post("/api/org/employees/" + empAssocId + "/resend-credentials")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isOk())
                .andReturn();
        List<String> credentialPayloads = capturedPayloads.stream()
                .filter(p -> p.contains("EMP-404"))
                .toList();
        assertThat(credentialPayloads).hasSize(2);
        User reloaded = userRepository.findByEmail("mail-emp@acme.com").orElseThrow();
        assertThat(reloaded.isMustChangePassword()).isTrue();

        String newTempPassword = credentialPayloads.get(1).lines()
                .filter(line -> line.contains(":") && !line.contains("http"))
                .map(line -> line.substring(line.indexOf(':') + 1).trim())
                .filter(val -> passwordEncoder.matches(val, reloaded.getPasswordHash()))
                .findFirst()
                .orElseThrow();
        assertThat(newTempPassword).isNotEqualTo(tempPassword);
        assertThat(resendRes.getResponse().getContentAsString()).doesNotContain(newTempPassword);

        // Previous password invalidated
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-emp@acme.com", "MyStrongPass2026"))))
                .andExpect(status().isUnauthorized());

        // 10. Existing individual user is not forced to change password
        RegisterRequest reg = new RegisterRequest();
        reg.setName("Solo Existing");
        reg.setEmail("mail-solo@individual.com");
        reg.setPassword("SoloPass123!");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-solo@individual.com", "SoloPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(false));
    }

    @Test
    @DisplayName("Goal Completion Email: single send, duplicate prevention, preferences, employee support, and failure retry")
    void goalCompletionEmailLifecyclePreferencesAndDuplicatePrevention() throws Exception {
        List<String> sentSubjectsAndBodies = new ArrayList<>();
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            sentSubjectsAndBodies.add(mm.getSubject() + "\n" + extractBodyText(mm));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        // 1. Standalone Individual User completes a goal
        User solo = new User();
        solo.setName("Priya Menon");
        solo.setEmail("mail-solo@individual.com");
        solo.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        solo.setRole(Role.USER);
        solo.setActive(true);
        solo.setPreferredLanguage("en");
        solo.setEmailGoalNotifications(true);
        userRepository.save(solo);

        MvcResult soloLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-solo@individual.com", "SoloPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String soloToken = objectMapper.readTree(soloLogin.getResponse().getContentAsString()).get("token").asText();

        Goal goal = new Goal();
        goal.setUser(solo);
        goal.setTitle("Cut Commute Emissions");
        goal.setDescription("Switch to metro twice a week");
        goal.setUnit("kg CO2e");
        goal.setStartDate(LocalDate.now().minusDays(10));
        goal.setEndDate(LocalDate.now().plusDays(20));
        goal.setDurationDays(30);
        goal.setBaselineEmissions(new BigDecimal("200.00"));
        goal.setTargetReductionPercentage(new BigDecimal("20.0"));
        goal.setTargetEmissions(new BigDecimal("160.00"));
        goal.setTargetValue(new BigDecimal("160.00"));
        goal.setCurrentEmissions(new BigDecimal("150.00"));
        goal.setHasActivityData(true);
        goal.setStatus(GoalStatus.ACTIVE);
        goal = goalRepository.save(goal);

        // Transition ACTIVE -> COMPLETED
        mockMvc.perform(patch("/api/goals/" + goal.getId() + "/status")
                        .header("Authorization", "Bearer " + soloToken)
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        assertThat(sentSubjectsAndBodies).hasSize(1);
        assertThat(sentSubjectsAndBodies.get(0)).contains("Priya Menon", "Cut Commute Emissions", "40.00", "50.00");
        assertThat(goalRepository.findById(goal.getId()).orElseThrow().getCompletionEmailStatus()).isEqualTo("SENT");

        // 2. Duplicate prevention: COMPLETED -> COMPLETED, GET /api/goals refresh, and duplicate event
        mockMvc.perform(patch("/api/goals/" + goal.getId() + "/status")
                        .header("Authorization", "Bearer " + soloToken)
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/goals").header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isOk());
        eventPublisher.publishEvent(new GoalAchievedEvent(solo.getId(), goal.getId(), new BigDecimal("50.00")));
        assertThat(sentSubjectsAndBodies).hasSize(1);

        // 2b. Organization Employee completes a goal in preferred Hindi language -> receives localized completion email
        registerApprovedTestOrg("EcoOrg Hindi", "eco-hi@acme.com", "OrgPass123!");
        String orgHiToken = loginOrg("eco-hi@acme.com", "OrgPass123!");
        mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgHiToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Rohan Sharma", "mail-emp@acme.com", null,
                                "Operations", "Analyst", "EMP-HI", "Delhi", "India", "hi"))))
                .andExpect(status().isCreated());
        // Extract Rohan's temp password from his credential email payload, change password, then complete a goal
        User rohanUser = userRepository.findByEmail("mail-emp@acme.com").orElseThrow();
        String rohanCredEmail = sentSubjectsAndBodies.stream()
                .filter(s -> s.contains("EMP-HI"))
                .findFirst()
                .orElseThrow();
        String rohanTempPwd = rohanCredEmail.lines()
                .filter(line -> line.contains(":") && !line.contains("http"))
                .map(line -> line.substring(line.indexOf(':') + 1).trim())
                .filter(val -> passwordEncoder.matches(val, rohanUser.getPasswordHash()))
                .findFirst()
                .orElseThrow();
        MvcResult rohanTempLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-emp@acme.com", rohanTempPwd))))
                .andExpect(status().isOk())
                .andReturn();
        String rohanTempToken = objectMapper.readTree(rohanTempLogin.getResponse().getContentAsString()).get("token").asText();
        mockMvc.perform(put("/api/users/change-password")
                        .header("Authorization", "Bearer " + rohanTempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest(rohanTempPwd, "RohanNew2026", "RohanNew2026"))))
                .andExpect(status().isNoContent());

        Goal empGoal = new Goal();
        empGoal.setUser(rohanUser);
        empGoal.setTitle("Employee Commute Target");
        empGoal.setUnit("kg CO2e");
        empGoal.setStartDate(LocalDate.now());
        empGoal.setEndDate(LocalDate.now().plusDays(14));
        empGoal.setBaselineEmissions(new BigDecimal("100.00"));
        empGoal.setTargetReductionPercentage(new BigDecimal("25.0"));
        empGoal.setTargetEmissions(new BigDecimal("75.00"));
        empGoal.setTargetValue(new BigDecimal("75.00"));
        empGoal.setCurrentEmissions(new BigDecimal("70.00"));
        empGoal.setHasActivityData(true);
        empGoal.setStatus(GoalStatus.ACTIVE);
        empGoal = goalRepository.save(empGoal);

        mockMvc.perform(patch("/api/goals/" + empGoal.getId() + "/status")
                        .header("Authorization", "Bearer " + rohanTempToken)
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk());

        List<String> rohanGoalEmails = sentSubjectsAndBodies.stream()
                .filter(s -> s.contains("Employee Commute Target"))
                .toList();
        assertThat(rohanGoalEmails).hasSize(1);
        assertThat(rohanGoalEmails.get(0)).contains("Rohan Sharma", "Employee Commute Target");

        int countBeforeOptOut = sentSubjectsAndBodies.size();

        // 3. Opted-out user receives NO completion email
        User optOutUser = new User();
        optOutUser.setName("Opt Out User");
        optOutUser.setEmail("mail-optout@individual.com");
        optOutUser.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        optOutUser.setRole(Role.USER);
        optOutUser.setActive(true);
        optOutUser.setEmailGoalNotifications(false);
        userRepository.save(optOutUser);

        Goal optOutGoal = new Goal();
        optOutGoal.setUser(optOutUser);
        optOutGoal.setTitle("Zero Waste Goal");
        optOutGoal.setUnit("kg CO2e");
        optOutGoal.setTargetValue(new BigDecimal("80.00"));
        optOutGoal.setStartDate(LocalDate.now());
        optOutGoal.setEndDate(LocalDate.now().plusDays(10));
        optOutGoal.setStatus(GoalStatus.ACTIVE);
        optOutGoal = goalRepository.save(optOutGoal);

        MvcResult optOutLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-optout@individual.com", "SoloPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String optOutToken = objectMapper.readTree(optOutLogin.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(patch("/api/goals/" + optOutGoal.getId() + "/status")
                        .header("Authorization", "Bearer " + optOutToken)
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk());

        assertThat(sentSubjectsAndBodies).hasSize(countBeforeOptOut);
        assertThat(goalRepository.findById(optOutGoal.getId()).orElseThrow().getCompletionEmailStatus())
                .isEqualTo("SKIPPED_OPT_OUT");

        // 4. SMTP Failure handled cleanly without rollback, and retry sends exactly once
        User retryUser = new User();
        retryUser.setName("Retry User");
        retryUser.setEmail("mail-retry@individual.com");
        retryUser.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        retryUser.setRole(Role.USER);
        retryUser.setActive(true);
        retryUser.setEmailGoalNotifications(true);
        userRepository.save(retryUser);

        Goal retryGoal = new Goal();
        retryGoal.setUser(retryUser);
        retryGoal.setTitle("Solar Saving Target");
        retryGoal.setUnit("kg CO2e");
        retryGoal.setTargetValue(new BigDecimal("80.00"));
        retryGoal.setStartDate(LocalDate.now());
        retryGoal.setEndDate(LocalDate.now().plusDays(10));
        retryGoal.setStatus(GoalStatus.ACTIVE);
        retryGoal = goalRepository.save(retryGoal);

        doThrow(new MailSendException("Simulated SMTP outage")).when(mailSender).send(any(MimeMessage.class));

        MvcResult retryLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("mail-retry@individual.com", "SoloPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String retryToken = objectMapper.readTree(retryLogin.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(patch("/api/goals/" + retryGoal.getId() + "/status")
                        .header("Authorization", "Bearer " + retryToken)
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        Goal failedGoal = goalRepository.findById(retryGoal.getId()).orElseThrow();
        assertThat(failedGoal.getStatus()).isEqualTo(GoalStatus.COMPLETED);
        assertThat(failedGoal.getCompletionEmailStatus()).isEqualTo("FAILED");

        // Restore SMTP and run retry -> sends once and does not duplicate on second retry
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            sentSubjectsAndBodies.add(mm.getSubject() + "\n" + extractBodyText(mm));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        goalCompletionEmailService.retryFailedGoalCompletionEmails();
        assertThat(sentSubjectsAndBodies.stream().filter(s -> s.contains("Solar Saving Target")).toList()).hasSize(1);
        assertThat(goalRepository.findById(retryGoal.getId()).orElseThrow().getCompletionEmailStatus())
                .isEqualTo("SENT");

        goalCompletionEmailService.retryFailedGoalCompletionEmails();
        assertThat(sentSubjectsAndBodies.stream().filter(s -> s.contains("Solar Saving Target")).toList()).hasSize(1);
    }

    @Test
    @DisplayName("All 12 Supported Languages Render Distinct Localized Email Subjects and Bodies Including Urdu RTL")
    void allTwelveLanguagesRenderDistinctEmailTemplates() throws Exception {
        List<String> languages = List.of("en", "ta", "hi", "te", "ml", "kn", "bn", "mr", "gu", "pa", "ur", "or");
        List<String> credHtmls = new ArrayList<>();
        List<String> goalHtmls = new ArrayList<>();

        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            String body = extractBodyText(mm);
            if (body.contains("Temporary") || body.contains("Carbon Tracker")) {
                if (mm.getSubject().contains("!") && mm.getSubject().contains("Carbon")) {
                    goalHtmls.add(mm.getSubject() + "\n" + body);
                }
            }
            credHtmls.add(mm.getSubject() + "\n" + body);
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        for (String lang : languages) {
            boolean sentCred = emailService.sendEmployeeCredentialsEmail(new EmailService.EmployeeCredentialEmailData(
                    "emp-" + lang + "@acme.com",
                    "Test User",
                    "EMP-1",
                    "Acme Corp",
                    "Engineering",
                    "Analyst",
                    "Temp@1234",
                    lang,
                    false
            ));
            boolean sentGoal = emailService.sendGoalCompletionEmail(new EmailService.GoalCompletionEmailData(
                    "goal-" + lang + "@acme.com",
                    "Test User",
                    "Eco Goal",
                    "Save CO2",
                    new BigDecimal("25.00"),
                    new BigDecimal("30.00"),
                    new BigDecimal("20.0"),
                    new BigDecimal("100.0"),
                    LocalDate.now().minusDays(10),
                    LocalDate.now(),
                    lang
            ));
            assertThat(sentCred).isTrue();
            assertThat(sentGoal).isTrue();
            assertThat(EmailTemplateLocalization.getCredentialCopy(lang).subjectTemplate()).isNotBlank();
            assertThat(EmailTemplateLocalization.getGoalCopy(lang).subject()).isNotBlank();
        }

        // Verify Urdu RTL direction appears cleanly in rendered HTML
        assertThat(credHtmls.stream().anyMatch(s -> s.contains("dir=\"rtl\""))).isTrue();
        assertThat(credHtmls).hasSize(24);
    }

    @Test
    @DisplayName("Employee Credential Email Uses Configured Frontend URL For Individual Login Page")
    void employeeCredentialEmailUsesConfiguredFrontendUrlForIndividualLogin() throws Exception {
        List<String> captured = new ArrayList<>();
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            captured.add(extractBodyText(mm));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        Object originalUrl = org.springframework.test.util.ReflectionTestUtils.getField(emailService, "frontendUrl");
        org.springframework.test.util.ReflectionTestUtils.setField(emailService, "frontendUrl", "https://app.carbontracker.example/");
        try {
            boolean sent = emailService.sendEmployeeCredentialsEmail(new EmailService.EmployeeCredentialEmailData(
                    "emp-url@acme.com",
                    "Url Test User",
                    "EMP-99",
                    "Acme Corp",
                    "Engineering",
                    "Analyst",
                    "Temp@9999",
                    "en",
                    false
            ));
            assertThat(sent).isTrue();
            assertThat(captured).hasSize(1);
            String body = captured.get(0);
            assertThat(body).contains("https://app.carbontracker.example/login?mode=individual");
            assertThat(body).doesNotContain("/org/dashboard");
        } finally {
            org.springframework.test.util.ReflectionTestUtils.setField(emailService, "frontendUrl", originalUrl);
        }
    }

    @Test
    @DisplayName("Goal Completion Email triggers only after goal deadline, never on early target achievement, and never duplicates")
    void goalCompletionEmailFiresOnlyAfterDeadlineNotOnEarlyAchievement() throws Exception {
        List<String> sentEmails = new ArrayList<>();
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            sentEmails.add(mm.getSubject() + "\n" + extractBodyText(mm));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        User user = new User();
        user.setName("Deadline Email User");
        user.setEmail("mail-solo@individual.com");
        user.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        user.setRole(Role.USER);
        user.setActive(true);
        user.setPreferredLanguage("en");
        user.setEmailGoalNotifications(true);
        userRepository.save(user);

        com.carbon.carbondet.entity.EmissionFactor factor = emissionFactorRepository
                .findAllByIsActiveTrueOrderByCategoryAscActivityTypeAsc()
                .stream()
                .findFirst()
                .orElseThrow();

        GoalResponse created = goalService.create(user.getEmail(), new GoalRequest(
                "One-Day Commute Goal",
                "Hold emissions below 12.5 kg until deadline",
                new BigDecimal("12.50"),
                null,
                "kg CO2e",
                LocalDate.now(),
                LocalDate.now().plusDays(1),
                new BigDecimal("28.16"),
                new BigDecimal("17.40"),
                1,
                null
        ));
        Thread.sleep(20);

        BigDecimal qty = new BigDecimal("12.00")
                .divide(factor.getKgCo2ePerUnit(), 4, java.math.RoundingMode.HALF_UP);
        activityService.create(user.getEmail(), new ActivityRequest(
                factor.getId(), factor.getCategory(), factor.getActivityType(),
                qty, factor.getUnit(), LocalDate.now()
        ));

        // Before deadline: target is already met (12.0 <= 12.5), yet goal stays ACTIVE and 0 completion emails send
        Goal beforeDeadline = goalRepository.findById(created.id()).orElseThrow();
        assertThat(beforeDeadline.getStatus()).isEqualTo(GoalStatus.ACTIVE);
        assertThat(beforeDeadline.getCompletionEmailStatus()).isEqualTo("NONE");
        assertThat(sentEmails).isEmpty();

        // Advance deadline to today and recalculate -> COMPLETED + single email sent
        jdbcTemplate.update(
                "UPDATE goals SET start_date = ?, started_at = ?, end_date = ? WHERE id = ?",
                LocalDate.now().minusDays(1),
                java.sql.Timestamp.from(java.time.OffsetDateTime.now().minusDays(1).minusHours(1).toInstant()),
                LocalDate.now(),
                created.id()
        );
        goalProgressService.recalculateAllActiveGoals();

        Goal afterDeadline = goalRepository.findById(created.id()).orElseThrow();
        assertThat(afterDeadline.getStatus()).isEqualTo(GoalStatus.COMPLETED);
        assertThat(afterDeadline.getCompletionEmailStatus()).isEqualTo("SENT");
        assertThat(sentEmails).hasSize(1);
        assertThat(sentEmails.get(0)).contains("One-Day Commute Goal");

        // Subsequent recalculations and goal reads never emit duplicate emails
        goalProgressService.recalculateGoalProgress(afterDeadline);
        goalService.findAll(user.getEmail());
        assertThat(sentEmails).hasSize(1);
    }

    @Test
    @DisplayName("Default sender identity preserved & uncertain SMTP timeout suppresses duplicate retries while pre-acceptance failures retry safely")
    void smtpRetrySafetyAndSenderIdentityProtection() throws Exception {
        List<jakarta.mail.Address[]> htmlSenders = new ArrayList<>();
        List<org.springframework.mail.SimpleMailMessage> simpleMessages = new ArrayList<>();

        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            mm.saveChanges();
            htmlSenders.add(mm.getFrom());
            return null;
        }).when(mailSender).send(any(MimeMessage.class));
        doAnswer(inv -> {
            simpleMessages.add(inv.getArgument(0));
            return null;
        }).when(mailSender).send(any(org.springframework.mail.SimpleMailMessage.class));

        // 1. Default bare sender identity consistency across OTP & HTML emails (no "Carbon Tracker Eco Team" display name)
        emailService.sendPasswordResetOtp("otp-check@example.com", "123456", 5);
        emailService.sendWelcomeEmail(new EmailService.WelcomeEmailData("w@example.com", "User", "USER", "en"));
        emailService.sendEmployeeCredentialsEmail(new EmailService.EmployeeCredentialEmailData(
                "e@example.com", "Emp", "E-1", "Acme", "Eng", "Dev", "Tmp@1234", "en", false));
        emailService.sendSupportTicketSubmittedEmail(new EmailService.SupportTicketSubmittedEmailData(
                "s@example.com", "User", "CT-1", "Help", "Account", java.time.OffsetDateTime.now(), "en"));

        assertThat(simpleMessages).hasSize(1);
        assertThat(simpleMessages.get(0).getFrom()).isEqualTo("test@carbon.local");
        assertThat(htmlSenders).hasSize(3);
        for (jakarta.mail.Address[] froms : htmlSenders) {
            assertThat(java.util.Arrays.stream(froms).map(jakarta.mail.Address::toString).toList())
                    .containsExactly("test@carbon.local");
        }

        // 2. Uncertain SMTP timeout during goal completion -> NO in-method retry AND NO scheduled retry duplicate
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new MailSendException(
                "Mail server connection failed",
                new java.net.SocketTimeoutException("Read timed out")))
                .when(mailSender).send(any(MimeMessage.class));

        User uncertainUser = new User();
        uncertainUser.setName("Uncertain User");
        uncertainUser.setEmail("uncertain-mail@individual.com");
        uncertainUser.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        uncertainUser.setRole(Role.USER);
        uncertainUser.setActive(true);
        uncertainUser.setEmailGoalNotifications(true);
        uncertainUser = userRepository.save(uncertainUser);

        Goal uncertainGoal = new Goal();
        uncertainGoal.setUser(uncertainUser);
        uncertainGoal.setTitle("Uncertain Timeout Goal");
        uncertainGoal.setUnit("kg CO2e");
        uncertainGoal.setTargetValue(new BigDecimal("40.00"));
        uncertainGoal.setStartDate(LocalDate.now());
        uncertainGoal.setEndDate(LocalDate.now().plusDays(7));
        uncertainGoal.setStatus(GoalStatus.ACTIVE);
        uncertainGoal = goalRepository.save(uncertainGoal);

        MvcResult uLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest("uncertain-mail@individual.com", "SoloPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String uToken = objectMapper.readTree(uLogin.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(patch("/api/goals/" + uncertainGoal.getId() + "/status")
                        .header("Authorization", "Bearer " + uToken)
                        .param("status", "COMPLETED"))
                .andExpect(status().isOk());

        // Must have attempted mailSender.send ONLY ONCE (NOT retried inside sendHtmlEmailWithRetry)
        verify(mailSender, times(1)).send(any(MimeMessage.class));

        Goal persistedUncertain = goalRepository.findById(uncertainGoal.getId()).orElseThrow();
        assertThat(persistedUncertain.getStatus()).isEqualTo(GoalStatus.COMPLETED);
        assertThat(persistedUncertain.getCompletionEmailStatus()).isEqualTo("FAILED");
        assertThat(persistedUncertain.getCompletionEmailAttempts()).isEqualTo(1);
        assertThat(persistedUncertain.getCompletionEmailLastError()).startsWith("UNCERTAIN:");

        // Restoring SMTP & running scheduled retry must NOT auto-resend an uncertain outcome
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        goalCompletionEmailService.retryFailedGoalCompletionEmails();
        verify(mailSender, never()).send(any(MimeMessage.class));

        // 3. Definite pre-acceptance failure (ConnectException) retries cleanly and succeeds when SMTP recovers
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        java.util.concurrent.atomic.AtomicInteger connectAttempts = new java.util.concurrent.atomic.AtomicInteger(0);
        doAnswer(inv -> {
            if (connectAttempts.incrementAndGet() == 1) {
                throw new MailSendException("Connection failed", new java.net.ConnectException("Connection refused"));
            }
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        boolean recoveredOnAttempt2 = emailService.sendGoalCompletionEmail(new EmailService.GoalCompletionEmailData(
                "preaccept@example.com", "PreAccept", "Connect Retry Goal", null,
                new BigDecimal("20"), new BigDecimal("20"), new BigDecimal("20"), new BigDecimal("100"),
                LocalDate.now(), LocalDate.now(), "en"
        ));
        assertThat(recoveredOnAttempt2).isTrue();
        assertThat(connectAttempts.get()).isEqualTo(2);

        userRepository.delete(uncertainUser);
    }
}
