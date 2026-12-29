package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.OrganizationAuditLogRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.oauth2.CustomOAuth2UserService;
import com.carbon.carbondet.security.oauth2.OAuth2AuthenticationSuccessHandler;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.EmailTemplateLocalization;
import com.carbon.carbondet.service.OrganizationAuthService;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class WelcomeEmailIntegrationTest extends AbstractIntegrationTest {

    record CapturedWelcomeEmail(List<String> from, List<String> to, String subject, String bodyContent) {}

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @Autowired
    private OrganizationAuditLogRepository organizationAuditLogRepository;

    @Autowired
    private CustomOAuth2UserService customOAuth2UserService;

    @Autowired
    private OAuth2AuthenticationSuccessHandler oAuth2SuccessHandler;

    @Autowired
    private EmailService emailService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private JavaMailSender mailSender;

    @MockitoBean
    private StringRedisTemplate redisTemplate;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private List<CapturedWelcomeEmail> sentEmails;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        reset(mailSender, redisTemplate);
        sentEmails = Collections.synchronizedList(new ArrayList<>());

        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            mm.saveChanges();
            Address[] senders = mm.getFrom();
            List<String> fromList = senders == null ? List.of() : Arrays.stream(senders).map(Address::toString).toList();
            Address[] rcpts = mm.getAllRecipients();
            List<String> toList = rcpts == null ? List.of() : Arrays.stream(rcpts).map(Address::toString).toList();
            StringBuilder sb = new StringBuilder();
            collectMimeParts(mm.getContent(), sb);
            sentEmails.add(new CapturedWelcomeEmail(fromList, toList, mm.getSubject(), sb.toString()));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        Map<String, String> mockRedisStore = new ConcurrentHashMap<>();
        doAnswer(inv -> {
            mockRedisStore.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), anyString(), any(java.time.Duration.class));
        when(valueOps.getAndDelete(anyString())).thenAnswer(inv -> mockRedisStore.remove(inv.getArgument(0)));

        organizationAuditLogRepository.deleteAll();
        organizationEmployeeRepository.deleteAll();
        organizationRepository.deleteAll();

        for (String email : new String[]{
                "welcome_ind@example.com",
                "welcome_oauth@example.com",
                "welcome_emp@acme.com",
                "welcome_fail@example.com",
                "welcome_concurrent@example.com",
                "welcome_legacy@example.com"
        }) {
            userRepository.findByEmail(email).ifPresent(userRepository::delete);
        }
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

    private void registerIndividual(String name, String email, String password) throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setName(name);
        req.setEmail(email);
        req.setPassword(password);
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Test 1 & 2: First login of newly registered individual sends single Welcome Email; second login does not duplicate")
    void test1And2_individualFirstLoginWelcomeAndNoDuplicateOnSubsequentLogin() throws Exception {
        registerIndividual("Priya Sharma", "welcome_ind@example.com", "Secret123!");
        List<CapturedWelcomeEmail> userMailsOnRegister = sentEmails.stream()
                .filter(m -> m.to().contains("welcome_ind@example.com"))
                .toList();
        assertThat(userMailsOnRegister).isEmpty();
        sentEmails.clear();

        // First login -> Welcome Email sent
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("welcome_ind@example.com", "Secret123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        List<CapturedWelcomeEmail> indWelcomes = sentEmails.stream()
                .filter(m -> m.to().contains("welcome_ind@example.com"))
                .toList();
        assertThat(indWelcomes).hasSize(1);
        CapturedWelcomeEmail mail = indWelcomes.get(0);
        assertThat(mail.to()).containsExactly("welcome_ind@example.com");
        assertThat(mail.subject()).contains("Welcome to Carbon Tracker");
        assertThat(mail.bodyContent()).contains("Hello Priya Sharma,");
        assertThat(mail.bodyContent()).contains("01 – Track Your Activities");
        assertThat(mail.bodyContent()).contains("02 – Understand Your Impact");
        assertThat(mail.bodyContent()).contains("03 – Set Reduction Goals");
        assertThat(mail.bodyContent()).contains("04 – Make Smarter Choices");
        assertThat(mail.bodyContent()).contains("Personal Carbon Dashboard");
        assertThat(mail.bodyContent()).contains("AI-Powered Recommendations");
        assertThat(mail.bodyContent()).contains("Carbon Reduction Goals");
        assertThat(mail.bodyContent()).contains("Leadership Board");
        assertThat(mail.bodyContent()).contains("Achievements &amp; Badges");
        assertThat(mail.bodyContent()).contains("Analytics &amp; Reports");
        assertThat(mail.bodyContent()).contains("Explore Your Dashboard");
        assertThat(mail.bodyContent()).contains("/dashboard");
        assertThat(mail.bodyContent()).contains("/support");
        assertThat(mail.bodyContent()).contains("Small Actions. Lower Emissions. Bigger Impact.");
        assertThat(mail.bodyContent()).doesNotContain("Secret123!");

        User persisted = userRepository.findByEmail("welcome_ind@example.com").orElseThrow();
        assertThat(persisted.getWelcomeEmailStatus()).isEqualTo("SENT");
        assertThat(persisted.getWelcomeEmailSentAt()).isNotNull();
        assertThat(persisted.isWelcomeEmailEligible()).isFalse();

        // Second login -> NO duplicate email
        sentEmails.clear();
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("welcome_ind@example.com", "Secret123!"))))
                .andExpect(status().isOk());

        assertThat(sentEmails).isEmpty();
    }

    @Test
    @DisplayName("Test 3 & 4: New Google OAuth user first login sends Welcome Email once; repeat Google OAuth login does not")
    void test3And4_googleOAuthFirstLoginAndSubsequentLogin() throws Exception {
        ClientRegistration registration = ClientRegistration.withRegistrationId("google")
                .clientId("client")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://www.googleapis.com/oauth2/v3/userinfo")
                .userNameAttributeName("sub")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER, "token-val", Instant.now(), Instant.now().plusSeconds(300));
        OAuth2UserRequest req = new OAuth2UserRequest(registration, token);
        OAuth2User googleUser = new DefaultOAuth2User(
                List.of(() -> "ROLE_USER"),
                Map.of("sub", "google-123", "email", "welcome_oauth@example.com", "email_verified", true, "name", "Aarav OAuth"),
                "sub"
        );

        // First-time Google OAuth registration & success callback
        OAuth2User firstPrincipal = customOAuth2UserService.processOAuth2User(req, googleUser);
        MockHttpServletRequest servletReq = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        servletReq.setServerName("localhost");
        MockHttpServletResponse servletRes = new MockHttpServletResponse();
        oAuth2SuccessHandler.onAuthenticationSuccess(servletReq, servletRes, new TestingAuthenticationToken(firstPrincipal, null, "ROLE_USER"));

        // Handler alone must NOT publish UserFirstLoginEvent before Redis code exchange
        assertThat(sentEmails).isEmpty();

        // Exchange code just like frontend does
        String redirectedUrl = servletRes.getRedirectedUrl();
        String code = redirectedUrl.substring(redirectedUrl.indexOf("code=") + 5);
        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuth2CodeExchangeRequest(code))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("welcome_oauth@example.com"));

        // Only ONE welcome email sent for the entire first OAuth sign-in, using default bare sender identity
        assertThat(sentEmails).hasSize(1);
        assertThat(sentEmails.get(0).from()).containsExactly("test@carbon.local");
        assertThat(sentEmails.get(0).to()).containsExactly("welcome_oauth@example.com");
        assertThat(sentEmails.get(0).bodyContent()).contains("Hello Aarav OAuth,");

        // Second Google OAuth login -> NO duplicate welcome email
        sentEmails.clear();
        OAuth2User secondPrincipal = customOAuth2UserService.processOAuth2User(req, googleUser);
        MockHttpServletResponse secondRes = new MockHttpServletResponse();
        oAuth2SuccessHandler.onAuthenticationSuccess(servletReq, secondRes, new TestingAuthenticationToken(secondPrincipal, null, "ROLE_USER"));
        String secondRedirect = secondRes.getRedirectedUrl();
        String secondCode = secondRedirect.substring(secondRedirect.indexOf("code=") + 5);
        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuth2CodeExchangeRequest(secondCode))))
                .andExpect(status().isOk());

        assertThat(sentEmails).isEmpty();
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
        sentEmails.clear();
    }

    @Test
    @DisplayName("Test 5: Employee forced password-change waits until initial password change completes, then sends Welcome Email once")
    void test5_employeeForcedPasswordChangeSendsWelcomeEmailOnceAtAppropriateStage() throws Exception {
        registerApprovedTestOrg("Acme Green Co", "org-emp-wel@acme.com", "OrgPass123!");
        MvcResult orgLoginRes = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("org-emp-wel@acme.com", "OrgPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String orgToken = objectMapper.readTree(orgLoginRes.getResponse().getContentAsString()).get("token").asText();

        // Org creates employee (temporary credential email sent, NOT welcome email)
        sentEmails.clear();
        mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Meera Employee", "welcome_emp@acme.com", null,
                                "Operations", "Specialist", "EMP-W1", "Chennai", "India", "ta"))))
                .andExpect(status().isCreated());

        // Temporary credentials email was sent to employee (1 email), no welcome email yet; admin alerts must not leak passwords
        List<CapturedWelcomeEmail> empCredMails = sentEmails.stream()
                .filter(m -> m.to().contains("welcome_emp@acme.com"))
                .toList();
        assertThat(empCredMails).hasSize(1);
        User empUser = userRepository.findByEmail("welcome_emp@acme.com").orElseThrow();
        String tempPwd = empCredMails.get(0).bodyContent().lines()
                .filter(l -> l.contains(":") && !l.contains("http"))
                .map(l -> l.substring(l.indexOf(':') + 1).trim())
                .filter(v -> passwordEncoder.matches(v, empUser.getPasswordHash()))
                .findFirst()
                .orElseThrow();
        assertThat(sentEmails.stream().filter(m -> !m.to().contains("welcome_emp@acme.com")).toList())
                .allSatisfy(m -> {
                    assertThat(m.bodyContent()).contains("Admin Notification");
                    assertThat(m.bodyContent()).doesNotContain(tempPwd);
                });

        // Employee logs in with temporary password -> mustChangePassword = true -> NO welcome email yet
        sentEmails.clear();
        MvcResult tempLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("welcome_emp@acme.com", tempPwd))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();
        String empJwt = objectMapper.readTree(tempLogin.getResponse().getContentAsString()).get("token").asText();
        assertThat(sentEmails).isEmpty();

        // Employee completes mandatory password change -> Tamil Welcome Email sent cleanly!
        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + empJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PasswordChangeRequest(tempPwd, "NewEmpPass99!", "NewEmpPass99!"))))
                .andExpect(status().isNoContent());

        assertThat(sentEmails).hasSize(1);
        CapturedWelcomeEmail empWelcome = sentEmails.get(0);
        assertThat(empWelcome.to()).containsExactly("welcome_emp@acme.com");
        assertThat(empWelcome.bodyContent()).contains("வணக்கம் Meera Employee,");
        assertThat(empWelcome.bodyContent()).doesNotContain(tempPwd);
        assertThat(empWelcome.bodyContent()).doesNotContain("NewEmpPass99!");

        // Subsequent login -> NO duplicate welcome email
        sentEmails.clear();
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("welcome_emp@acme.com", "NewEmpPass99!"))))
                .andExpect(status().isOk());
        assertThat(sentEmails).isEmpty();
    }

    @Test
    @DisplayName("Test 6: Organization first login sends Org-specific Welcome Email with /org/dashboard and only Org features")
    void test6_organizationLoginWelcomeEmailHasOrgDashboardAndOnlyOrgFeatures() throws Exception {
        registerApprovedTestOrg("Solaris Corp", "org-welcome@solaris.io", "OrgPass123!");
        assertThat(sentEmails).isEmpty();

        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("org-welcome@solaris.io", "OrgPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZATION"));

        assertThat(sentEmails).hasSize(1);
        CapturedWelcomeEmail orgWelcome = sentEmails.get(0);
        assertThat(orgWelcome.to()).containsExactly("org-welcome@solaris.io");
        assertThat(orgWelcome.bodyContent()).contains("Hello Solaris Corp,");
        assertThat(orgWelcome.bodyContent()).contains("/org/dashboard");
        assertThat(orgWelcome.bodyContent()).contains("Organization Dashboard");
        assertThat(orgWelcome.bodyContent()).contains("Employee Management");
        assertThat(orgWelcome.bodyContent()).contains("Organization Analytics");
        assertThat(orgWelcome.bodyContent()).doesNotContain("Leadership Board");
        assertThat(orgWelcome.bodyContent()).doesNotContain("AI-Powered Recommendations");
        assertThat(orgWelcome.bodyContent()).doesNotContain("Achievements &amp; Badges");

        // Second org login -> NO duplicate email
        sentEmails.clear();
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("org-welcome@solaris.io", "OrgPass123!"))))
                .andExpect(status().isOk());
        assertThat(sentEmails).isEmpty();
    }

    @Test
    @DisplayName("Test 7: SMTP email failure does not prevent successful login")
    void test7_emailFailureStillAllowsSuccessfulLogin() throws Exception {
        registerIndividual("Resilient User", "welcome_fail@example.com", "Secret123!");
        doThrow(new MailSendException("SMTP offline")).when(mailSender).send(any(MimeMessage.class));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("welcome_fail@example.com", "Secret123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        User persisted = userRepository.findByEmail("welcome_fail@example.com").orElseThrow();
        assertThat(persisted.getWelcomeEmailStatus()).isEqualTo("FAILED");
    }

    @Test
    @DisplayName("Test 8: Concurrent first-login requests produce exactly one Welcome Email")
    void test8_concurrentFirstLoginsSendOnlyOneWelcomeEmail() throws Exception {
        registerIndividual("Concurrent User", "welcome_concurrent@example.com", "Secret123!");
        String payload = objectMapper.writeValueAsString(new LoginRequest("welcome_concurrent@example.com", "Secret123!"));

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                MvcResult res = mockMvc.perform(post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn();
                return res.getResponse().getStatus();
            }));
        }

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        for (Future<Integer> f : futures) {
            assertThat(f.get(10, TimeUnit.SECONDS)).isEqualTo(200);
        }
        pool.shutdownNow();

        List<CapturedWelcomeEmail> concurrentWelcomes = sentEmails.stream()
                .filter(m -> m.to().contains("welcome_concurrent@example.com"))
                .toList();
        assertThat(concurrentWelcomes).hasSize(1);
        assertThat(concurrentWelcomes.get(0).to()).containsExactly("welcome_concurrent@example.com");
        assertThat(sentEmails.stream().filter(m -> !m.to().contains("welcome_concurrent@example.com")).toList())
                .allSatisfy(m -> {
                    assertThat(m.bodyContent()).contains("Admin Notification");
                    assertThat(m.bodyContent()).doesNotContain("Secret123!");
                });
    }

    @Test
    @DisplayName("Test 9 & Legacy check: All 12 languages + Urdu RTL + deployed frontend URL + HTML escaping; existing users ignored")
    void test9AndLegacy_twelveLanguagesEscapingFrontendUrlAndExistingUsersIgnored() throws Exception {
        // Legacy/existing pre-deployment user (welcomeEmailEligible=false) must NOT receive welcome email on login
        User legacy = new User();
        legacy.setName("Legacy User");
        legacy.setEmail("welcome_legacy@example.com");
        legacy.setPasswordHash(passwordEncoder.encode("Secret123!"));
        legacy.setRole(Role.USER);
        legacy.setActive(true);
        legacy.setWelcomeEmailEligible(false);
        userRepository.save(legacy);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("welcome_legacy@example.com", "Secret123!"))))
                .andExpect(status().isOk());
        assertThat(sentEmails).isEmpty();

        // All 12 languages + configured frontend URL + XSS escaping check
        Object originalUrl = ReflectionTestUtils.getField(emailService, "frontendUrl");
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://app.carbontracker.example/");
        try {
            List<String> languages = List.of("en", "ta", "hi", "te", "ml", "kn", "bn", "mr", "gu", "pa", "ur", "or");
            for (String lang : languages) {
                EmailTemplateLocalization.WelcomeCopy copy = EmailTemplateLocalization.getWelcomeCopy(lang);
                assertThat(copy.subject()).isNotBlank();
                assertThat(copy.ctaButton()).isNotBlank();

                boolean ok = emailService.sendWelcomeEmail(new EmailService.WelcomeEmailData(
                        "lang-" + lang + "@example.com",
                        "User <script>alert(1)</script>",
                        "USER",
                        lang
                ));
                assertThat(ok).isTrue();
            }

            assertThat(sentEmails).hasSize(12);
            assertThat(sentEmails).allMatch(m -> m.from().equals(List.of("test@carbon.local")));
            assertThat(sentEmails.stream().anyMatch(m -> m.bodyContent().contains("dir=\"rtl\""))).isTrue();
            assertThat(sentEmails).allMatch(m -> m.bodyContent().contains("https://app.carbontracker.example/dashboard"));
            assertThat(sentEmails).allMatch(m -> m.bodyContent().contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        } finally {
            ReflectionTestUtils.setField(emailService, "frontendUrl", originalUrl);
        }
    }
}
