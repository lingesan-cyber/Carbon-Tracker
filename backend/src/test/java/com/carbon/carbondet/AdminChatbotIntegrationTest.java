package com.carbon.carbondet;

import com.carbon.carbondet.config.AdminChatbotGeminiProperties;
import com.carbon.carbondet.config.ChatbotGeminiProperties;
import com.carbon.carbondet.config.OrganizationChatbotGeminiProperties;
import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.*;
import com.carbon.carbondet.enums.*;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.AdminChatbotGeminiClient;
import com.carbon.carbondet.service.AdminOrganizationService;
import com.carbon.carbondet.service.AdminService;
import com.carbon.carbondet.service.RoleChatbotGeminiClientSupport.RoleChatContentTurn;
import com.carbon.carbondet.service.RoleChatbotGeminiClientSupport.RoleGeminiChatResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "carbon.admin.chatbot.gemini.api-key=test-shared-chatbot-key-11111",
        "carbon.admin.chatbot.gemini.model=gemini-3.5-flash-lite",
        "carbon.chatbot.gemini.api-key=test-shared-chatbot-key-11111",
        "carbon.chatbot.gemini.model=gemini-3.5-flash-lite",
        "carbon.org.chatbot.gemini.api-key=test-shared-chatbot-key-11111",
        "carbon.org.chatbot.gemini.model=gemini-3.5-flash-lite",
        "gemini.api.key=test-recommendations-key-99999"
})
class AdminChatbotIntegrationTest extends AbstractIntegrationTest {

    private static final String ADMIN_EMAIL = "admin-ai@carbon.local";
    private static final String INACTIVE_ADMIN_EMAIL = "admin-inactive-ai@carbon.local";
    private static final String SOLO_ACTIVE_EMAIL = "solo-active-ai@carbon.local";
    private static final String SOLO_INACTIVE_EMAIL = "solo-inactive-ai@carbon.local";
    private static final String EMP_ALPHA_1_EMAIL = "emp1-alpha@carbon.local";
    private static final String EMP_ALPHA_2_EMAIL = "emp2-alpha@carbon.local";
    private static final String EMP_BETA_1_EMAIL = "emp1-beta@carbon.local";
    private static final String ORG_ALPHA_EMAIL = "alpha-org-ai@carbon.local";
    private static final String ORG_BETA_EMAIL = "beta-org-ai@carbon.local";
    private static final String ORG_REJECTED_EMAIL = "rejected-org-ai@carbon.local";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private AdminChatbotGeminiProperties adminChatbotGeminiProperties;

    @Autowired
    private ChatbotGeminiProperties chatbotGeminiProperties;

    @Autowired
    private OrganizationChatbotGeminiProperties organizationChatbotGeminiProperties;

    @Value("${gemini.api.key:}")
    private String recommendationGeminiKey;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @Autowired
    private OrganizationDocumentRepository organizationDocumentRepository;

    @Autowired
    private OrganizationVerificationHistoryRepository organizationVerificationHistoryRepository;

    @Autowired
    private OrganizationAuditLogRepository organizationAuditLogRepository;

    @Autowired
    private OrganizationPasswordResetTokenRepository organizationPasswordResetTokenRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EmissionFactorRepository emissionFactorRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    @Autowired
    private GoalNotificationRepository goalNotificationRepository;

    @Autowired
    private SupportTicketRepository supportTicketRepository;

    @Autowired
    private SupportTicketReplyRepository supportTicketReplyRepository;

    @Autowired
    private SupportTicketHistoryRepository supportTicketHistoryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AdminService adminService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private AdminOrganizationService adminOrganizationService;

    @MockitoBean
    private AdminChatbotGeminiClient adminChatbotGeminiClient;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private EmissionFactor transportFactor;
    private EmissionFactor energyFactor;
    private EmissionFactor foodFactor;

    @BeforeEach
    void setUp() {
        Mockito.reset(adminChatbotGeminiClient, adminOrganizationService);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any())).thenReturn(
                new RoleGeminiChatResult(true, "Verified admin platform insight.", 200, null, null)
        );

        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        cleanTestData();

        transportFactor = emissionFactorRepository.findAll().stream()
                .filter(f -> "TRANSPORTATION".equalsIgnoreCase(f.getCategory()))
                .findFirst()
                .orElseThrow();
        energyFactor = emissionFactorRepository.findAll().stream()
                .filter(f -> "ENERGY".equalsIgnoreCase(f.getCategory()))
                .findFirst()
                .orElseThrow();
        foodFactor = emissionFactorRepository.findAll().stream()
                .filter(f -> "FOOD".equalsIgnoreCase(f.getCategory()))
                .findFirst()
                .orElseThrow();
    }

    @AfterEach
    void tearDown() {
        cleanTestData();
    }

    private void cleanTestData() {
        transactionTemplate.executeWithoutResult(status -> {
            goalNotificationRepository.deleteAll();
            supportTicketHistoryRepository.deleteAll();
            supportTicketReplyRepository.deleteAll();
            supportTicketRepository.deleteAll();
            organizationAuditLogRepository.deleteAll();
            organizationPasswordResetTokenRepository.deleteAll();
            organizationVerificationHistoryRepository.deleteAll();
            organizationDocumentRepository.deleteAll();
            organizationEmployeeRepository.deleteAll();
            organizationRepository.deleteAll();
            userBadgeRepository.deleteAll();
            goalRepository.deleteAll();
            activityLogRepository.deleteAll();
            userRepository.deleteAll();
        });
    }

    private User createUser(String name, String email, Role role, boolean active) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Pass1234!"));
        user.setRole(role);
        user.setActive(active);
        user.setPreferredLanguage("en");
        return userRepository.save(user);
    }

    private Organization createOrganization(
            String name,
            String email,
            String industry,
            OrganizationStatus status,
            OrganizationVerificationStatus verificationStatus) {
        Organization org = new Organization();
        org.setOrganizationName(name);
        org.setLegalOrganizationName(name + " Pvt Ltd");
        org.setEmail(email);
        org.setPasswordHash(passwordEncoder.encode("Pass1234!"));
        org.setIndustry(industry);
        org.setStatus(status);
        org.setVerificationStatus(verificationStatus);
        org.setConsentAccepted(true);
        org.setPreferredLanguage("en");
        return organizationRepository.save(org);
    }

    private OrganizationEmployee linkEmployee(Organization org, User user, String dept) {
        OrganizationEmployee oe = new OrganizationEmployee();
        oe.setOrganization(org);
        oe.setUser(user);
        oe.setDepartment(dept);
        return organizationEmployeeRepository.save(oe);
    }

    private void logActivity(User user, EmissionFactor factor, BigDecimal co2Kg, LocalDate logDate) {
        ActivityLog log = new ActivityLog();
        log.setUser(user);
        log.setEmissionFactor(factor);
        log.setCategory(factor.getCategory());
        log.setActivityType(factor.getActivityType());
        log.setQuantity(BigDecimal.TEN);
        log.setUnit(factor.getUnit());
        log.setEmissionFactorSnapshot(factor.getKgCo2ePerUnit());
        log.setCo2eKg(co2Kg);
        log.setLogDate(logDate);
        activityLogRepository.save(log);
    }

    private SupportTicket createSupportTicket(
            User user,
            String ticketNumber,
            String subject,
            TicketStatus status,
            TicketPriority priority) {
        SupportTicket ticket = new SupportTicket();
        ticket.setTicketNumber(ticketNumber);
        ticket.setUser(user);
        ticket.setSubject(subject);
        ticket.setCategory(TicketCategory.TECHNICAL_ISSUE);
        ticket.setPriority(priority);
        ticket.setDescription("Detailed description for " + ticketNumber);
        ticket.setStatus(status);
        return supportTicketRepository.save(ticket);
    }

    private void setUserCreatedAt(Long userId, OffsetDateTime createdAt) {
        jdbcTemplate.update("UPDATE users SET created_at = ? WHERE id = ?",
                Timestamp.from(createdAt.toInstant()), userId);
    }

    private void setTicketCreatedAt(Long ticketId, OffsetDateTime createdAt) {
        jdbcTemplate.update("UPDATE support_tickets SET created_at = ? WHERE id = ?",
                Timestamp.from(createdAt.toInstant()), ticketId);
    }

    private static String scale2(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    @Test
    @DisplayName("RBAC restricts /api/admin/chatbot/** to active ADMIN accounts (401 unauth, 403 USER/ORGANIZATION/inactive ADMIN)")
    void adminChatbotSecurityAndRoleIsolation() throws Exception {
        User activeAdmin = createUser("Admin User", ADMIN_EMAIL, Role.ADMIN, true);
        User inactiveAdmin = createUser("Inactive Admin", INACTIVE_ADMIN_EMAIL, Role.ADMIN, false);
        User soloUser = createUser("Solo User", SOLO_ACTIVE_EMAIL, Role.USER, true);
        Organization org = createOrganization(
                "Alpha Org", ORG_ALPHA_EMAIL, "Technology",
                OrganizationStatus.ACTIVE, OrganizationVerificationStatus.APPROVED);

        String adminToken = jwtService.generateToken(activeAdmin.getEmail(), activeAdmin.getId());
        String inactiveAdminToken = jwtService.generateToken(inactiveAdmin.getEmail(), inactiveAdmin.getId());
        String userToken = jwtService.generateToken(soloUser.getEmail(), soloUser.getId());
        String orgToken = jwtService.generateOrganizationToken(org.getEmail(), org.getId());

        // 4. Unauthenticated -> 401
        mockMvc.perform(get("/api/admin/chatbot/status"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/chatbot/message")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Give me a platform summary\"}"))
                .andExpect(status().isUnauthorized());

        // 2. USER -> 403
        mockMvc.perform(get("/api/admin/chatbot/status")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Give me a platform summary\"}"))
                .andExpect(status().isForbidden());

        // 3. ORGANIZATION -> 403
        mockMvc.perform(get("/api/admin/chatbot/status")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Give me a platform summary\"}"))
                .andExpect(status().isForbidden());

        // Inactive ADMIN -> rejected (401/403 by JwtAuthenticationFilter/requireAdmin)
        mockMvc.perform(get("/api/admin/chatbot/status")
                        .header("Authorization", "Bearer " + inactiveAdminToken))
                .andExpect(status().is4xxClientError());

        // 1. Active ADMIN -> 200 on /status and /message
        mockMvc.perform(get("/api/admin/chatbot/status")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.suggestions").isArray())
                .andExpect(jsonPath("$.apiKey").doesNotExist());

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ChatbotMessageRequest("Give me an overall platform summary.", List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_SUMMARY"))
                .andExpect(jsonPath("$.aiAvailable").value(true));
    }

    @Test
    @DisplayName("Platform user, organization, emission analytics, and support ticket counts match DB exactly without PII")
    void platformStatsMatchDatabaseWithoutPii() throws Exception {
        User admin = createUser("Primary Admin", ADMIN_EMAIL, Role.ADMIN, true);
        User soloActive = createUser("Solo Active", SOLO_ACTIVE_EMAIL, Role.USER, true);
        User soloInactive = createUser("Solo Inactive", SOLO_INACTIVE_EMAIL, Role.USER, false);
        User empAlpha1 = createUser("Emp Alpha 1", EMP_ALPHA_1_EMAIL, Role.USER, true);
        User empAlpha2 = createUser("Emp Alpha 2", EMP_ALPHA_2_EMAIL, Role.USER, false);
        User empBeta1 = createUser("Emp Beta 1", EMP_BETA_1_EMAIL, Role.USER, true);

        // Push one standalone user and one admin back 20 days so this-week registration counts are distinct
        OffsetDateTime twentyDaysAgo = OffsetDateTime.now(ZoneId.systemDefault()).minusDays(20);
        setUserCreatedAt(soloInactive.getId(), twentyDaysAgo);
        setUserCreatedAt(admin.getId(), twentyDaysAgo);

        Organization alphaOrg = createOrganization(
                "Alpha CleanTech", ORG_ALPHA_EMAIL, "CleanTech",
                OrganizationStatus.ACTIVE, OrganizationVerificationStatus.APPROVED);
        Organization betaOrg = createOrganization(
                "Beta Logistics", ORG_BETA_EMAIL, "Logistics",
                OrganizationStatus.INACTIVE, OrganizationVerificationStatus.PENDING);
        createOrganization(
                "Gamma Rejected", ORG_REJECTED_EMAIL, "Manufacturing",
                OrganizationStatus.INACTIVE, OrganizationVerificationStatus.REJECTED);

        linkEmployee(alphaOrg, empAlpha1, "Engineering");
        linkEmployee(alphaOrg, empAlpha2, "Operations");
        linkEmployee(betaOrg, empBeta1, "Fleet");

        LocalDate today = LocalDate.now();
        LocalDate lastMonthDate = today.minusMonths(1).withDayOfMonth(Math.min(today.getDayOfMonth(), today.minusMonths(1).lengthOfMonth()));
        logActivity(soloActive, transportFactor, new BigDecimal("120.50"), today);
        logActivity(empAlpha1, energyFactor, new BigDecimal("45.25"), today);
        logActivity(empBeta1, foodFactor, new BigDecimal("30.00"), lastMonthDate);

        SupportTicket openTicket = createSupportTicket(soloActive, "CT-2026-OPEN01", "Open issue", TicketStatus.OPEN, TicketPriority.HIGH);
        SupportTicket inProgressTicket = createSupportTicket(empAlpha1, "CT-2026-PROG01", "In progress issue", TicketStatus.IN_PROGRESS, TicketPriority.MEDIUM);
        SupportTicket resolvedTicket = createSupportTicket(soloInactive, "CT-2026-RES001", "Old resolved issue", TicketStatus.RESOLVED, TicketPriority.LOW);
        setTicketCreatedAt(resolvedTicket.getId(), twentyDaysAgo);

        String adminToken = jwtService.generateToken(admin.getEmail(), admin.getId());
        ArgumentCaptor<String> sysCaptor = ArgumentCaptor.forClass(String.class);

        // 5. User stats: active/inactive/admin/standalone/employee & registered this week
        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "How many active, inactive, admin, standalone individual users, and organization employees are registered?",
                                List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_USER_STATS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        String userPrompt = sysCaptor.getValue();
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        OffsetDateTime weekStartOffset = weekStart.atStartOfDay(ZoneId.systemDefault()).toOffsetDateTime();
        long expectedWeekUsers = userRepository.countByCreatedAtGreaterThanEqual(weekStartOffset);
        assertThat(userPrompt)
                .contains("<verified_admin_data>")
                .contains("total_user_accounts_all_roles: 6")
                .contains("active_user_accounts_all_roles: 4")
                .contains("inactive_user_accounts_all_roles: 2")
                .contains("admin_accounts_total: 1")
                .contains("role_user_accounts_total: 5")
                .contains("standalone_individual_users_total: 2")
                .contains("standalone_individual_users_active: 1")
                .contains("standalone_individual_users_inactive: 1")
                .contains("organization_employee_accounts_total: 3")
                .contains("organization_employee_accounts_active: 2")
                .contains("organization_employee_accounts_inactive: 1")
                .contains("registered_this_week_all_accounts: " + expectedWeekUsers)
                .doesNotContain(ADMIN_EMAIL)
                .doesNotContain(SOLO_ACTIVE_EMAIL)
                .doesNotContain(EMP_ALPHA_1_EMAIL);

        // 6. Org stats: total, active, inactive, approved, pending, rejected, top org by employees
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any()))
                .thenReturn(new RoleGeminiChatResult(true, "Org stats.", 200, null, null));

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "Give me organization counts (active, approved, pending, rejected) and which organization has the most employees.",
                                List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_ORG_STATS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        String orgPrompt = sysCaptor.getValue();
        assertThat(orgPrompt)
                .contains("total_organizations: 3")
                .contains("active_organizations: 1")
                .contains("inactive_organizations: 2")
                .contains("verification_approved_organizations: 1")
                .contains("verification_pending_applications: 1")
                .contains("verification_rejected_applications: 1")
                .contains("total_organization_employees: 3")
                .contains("top_organization_by_employees: Alpha CleanTech (2 employees, 1 active)")
                .doesNotContain(ORG_ALPHA_EMAIL)
                .doesNotContain(ORG_BETA_EMAIL);

        // 7. Emission analytics: total, category breakdown, this month vs last month agree with ActivityLogRepository & AdminService
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any()))
                .thenReturn(new RoleGeminiChatResult(true, "Platform emissions.", 200, null, null));

        LocalDate curMonthStart = today.withDayOfMonth(1);
        LocalDate prevMonthStart = today.minusMonths(1).withDayOfMonth(1);
        LocalDate prevMonthEnd = today.minusMonths(1).withDayOfMonth(today.minusMonths(1).lengthOfMonth());
        BigDecimal expectedAllTime = activityLogRepository.sumCo2eAll();
        BigDecimal expectedCurMonth = activityLogRepository.sumCo2eAllBetween(curMonthStart, today);
        BigDecimal expectedPrevMonth = activityLogRepository.sumCo2eAllBetween(prevMonthStart, prevMonthEnd);
        Map<String, Object> adminOverview = adminService.overview(curMonthStart, today);
        assertThat(scale2((BigDecimal) adminOverview.get("totalEmissions"))).isEqualTo(scale2(expectedCurMonth));

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "What are total platform emissions, category breakdown, and this month vs last month?",
                                List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_EMISSION_ANALYTICS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        String emissionPrompt = sysCaptor.getValue();
        assertThat(emissionPrompt)
                .contains("total_logged_activities_all_time: 3")
                .contains("total_platform_emissions_kg_co2e: " + scale2(expectedAllTime))
                .contains("this_month_platform_emissions_kg_co2e: " + scale2(expectedCurMonth))
                .contains("last_month_platform_emissions_kg_co2e: " + scale2(expectedPrevMonth))
                .contains("TRANSPORTATION: 120.50 kg CO2e")
                .contains("ENERGY: 45.25 kg CO2e")
                .contains("FOOD: 30.00 kg CO2e");

        // 8. Support ticket counts: open, in_progress, pending, resolved, submitted this week
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any()))
                .thenReturn(new RoleGeminiChatResult(true, "Support ticket stats.", 200, null, null));

        long expectedTicketsThisWeek = supportTicketRepository.countByCreatedAtGreaterThanEqual(weekStartOffset);
        assertThat(expectedTicketsThisWeek).isEqualTo(2L);

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "How many support tickets are open, in progress, resolved, and submitted this week?",
                                List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_SUPPORT_STATS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        String supportPrompt = sysCaptor.getValue();
        assertThat(supportPrompt)
                .contains("total_tickets: 3")
                .contains("open_tickets: 1")
                .contains("in_progress_tickets: 1")
                .contains("pending_tickets_open_plus_in_progress: 2")
                .contains("resolved_tickets: 1")
                .contains("closed_tickets: 0")
                .contains("high_priority_tickets: 1")
                .contains("submitted_this_week: 2");
        assertThat(openTicket.getId()).isNotNull();
        assertThat(inProgressTicket.getId()).isNotNull();
    }

    @Test
    @DisplayName("General sustainability skips DB context, multi-turn follow-ups and >12-turn bounded history work cleanly")
    void generalSustainabilityFollowUpsAndBoundedHistory() throws Exception {
        User admin = createUser("Admin User", ADMIN_EMAIL, Role.ADMIN, true);
        String adminToken = jwtService.generateToken(admin.getEmail(), admin.getId());
        ArgumentCaptor<String> sysCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<List<RoleChatContentTurn>> turnsCaptor = ArgumentCaptor.forClass(List.class);

        // 9. General sustainability skips <verified_admin_data>
        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "What is carbon footprint?", List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("GENERAL_SUSTAINABILITY"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        assertThat(sysCaptor.getValue()).doesNotContain("<verified_admin_data>");

        // 10a. Multi-turn follow-up: "What about organizations?" after user stats -> PLATFORM_ORG_STATS
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any()))
                .thenReturn(new RoleGeminiChatResult(true, "Organization breakdown.", 200, null, null));

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "What about organizations?",
                                List.of(
                                        new ChatbotMessageRequest.ConversationTurn("user", "How many active users do we have?"),
                                        new ChatbotMessageRequest.ConversationTurn("assistant", "There is 1 active admin user.")
                                ),
                                "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_ORG_STATS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        assertThat(sysCaptor.getValue())
                .contains("<verified_admin_data>")
                .contains("ORGANIZATION_STATISTICS:");

        // 10b. Multi-turn follow-up: "What about last month?" after emissions -> PLATFORM_EMISSION_ANALYTICS
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any()))
                .thenReturn(new RoleGeminiChatResult(true, "Last month platform emissions.", 200, null, null));

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "What about last month?",
                                List.of(
                                        new ChatbotMessageRequest.ConversationTurn("user", "What are the total platform emissions this month?"),
                                        new ChatbotMessageRequest.ConversationTurn("assistant", "This month platform emissions are 0.00 kg CO2e.")
                                ),
                                "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_EMISSION_ANALYTICS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        assertThat(sysCaptor.getValue())
                .contains("<verified_admin_data>")
                .contains("EMISSION_ANALYTICS:")
                .contains("last_month_platform_emissions_kg_co2e:");

        // 10c. >12-turn bounded history with long (>2500-char) assistant turns succeeds & summarizes older turns
        String longAssistantSummary = "Platform summary report:\n"
                + "**Total Users**: 1 active admin.\n"
                + "- **Organizations**: 0 registered.\n"
                + ("Detailed platform governance and emissions monitoring commentary for administrators. ".repeat(35))
                + "\nNext step: monitor verification queue.";
        assertThat(longAssistantSummary.length()).isGreaterThan(2500);

        List<ChatbotMessageRequest.ConversationTurn> sixteenTurns = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            sixteenTurns.add(new ChatbotMessageRequest.ConversationTurn(
                    "user",
                    i == 1 ? "Give me an overall platform summary." : "Follow-up admin question " + i
            ));
            sixteenTurns.add(new ChatbotMessageRequest.ConversationTurn("assistant", longAssistantSummary));
        }

        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        Mockito.when(adminChatbotGeminiClient.generateReply(anyString(), any()))
                .thenReturn(new RoleGeminiChatResult(true, "Support ticket queue is empty.", 200, null, null));

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "What about support tickets?",
                                sixteenTurns,
                                "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_SUPPORT_STATS"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), turnsCaptor.capture());
        List<RoleChatContentTurn> boundedTurns = turnsCaptor.getValue();
        assertThat(boundedTurns.size()).isLessThanOrEqualTo(11);
        assertThat(sysCaptor.getValue()).contains("<earlier_conversation_summary>");
        assertThat(boundedTurns).allSatisfy(t -> assertThat(t.text()).doesNotContain("<verified_admin_data>"));
    }

    @Test
    @DisplayName("Shared Carbon credentials, independent recommendations, missing key, DB failure, and zero-data honesty")
    void configIsolationMissingKeyDbFailureAndZeroDataHonesty() throws Exception {
        // Verify both role assistants reuse Carbon chatbot credentials while Recommendations stay independent.
        assertThat(adminChatbotGeminiProperties.isConfigured()).isTrue();
        assertThat(organizationChatbotGeminiProperties.isConfigured()).isTrue();
        assertThat(adminChatbotGeminiProperties.getApiKey()).isEqualTo(chatbotGeminiProperties.getApiKey());
        assertThat(organizationChatbotGeminiProperties.getApiKey()).isEqualTo(chatbotGeminiProperties.getApiKey());
        assertThat(adminChatbotGeminiProperties.getModel()).isEqualTo(chatbotGeminiProperties.getModel());
        assertThat(organizationChatbotGeminiProperties.getModel()).isEqualTo(chatbotGeminiProperties.getModel());
        assertThat(adminChatbotGeminiProperties.getApiKey()).isNotEqualTo(recommendationGeminiKey);
        assertThat(organizationChatbotGeminiProperties.getApiKey()).isNotEqualTo(recommendationGeminiKey);

        AdminChatbotGeminiProperties placeholderProps = new AdminChatbotGeminiProperties();
        placeholderProps.setApiKey("PASTE_ADMIN_CHATBOT_API_KEY");
        assertThat(placeholderProps.isConfigured()).isFalse();

        User admin = createUser("Admin User", ADMIN_EMAIL, Role.ADMIN, true);
        String adminToken = jwtService.generateToken(admin.getEmail(), admin.getId());
        ArgumentCaptor<String> sysCaptor = ArgumentCaptor.forClass(String.class);

        // Zero-data honesty when DB has 0 orgs, 0 activities, 0 tickets
        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "Give me an overall platform summary.", List.of(), "en"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PLATFORM_SUMMARY"));

        Mockito.verify(adminChatbotGeminiClient).generateReply(sysCaptor.capture(), any());
        assertThat(sysCaptor.getValue())
                .contains("total_organizations: 0")
                .contains("top_organization_by_employees: NONE (0 organization employees recorded)")
                .contains("total_logged_activities_all_time: 0")
                .contains("total_platform_emissions_kg_co2e: 0.00")
                .contains("CATEGORY_BREAKDOWN_ALL_TIME_KG_CO2E: NONE (0 recorded activities across platform)")
                .contains("total_tickets: 0");

        // 11a. Missing key -> 503 CHATBOT_NOT_CONFIGURED without calling generateReply
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(false);

        mockMvc.perform(get("/api/admin/chatbot/status")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));

        mockMvc.perform(post("/api/admin/chatbot/message")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                "How many users are active?", List.of(), "en"))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.aiAvailable").value(false))
                .andExpect(jsonPath("$.errorCode").value("CHATBOT_NOT_CONFIGURED"));

        Mockito.verify(adminChatbotGeminiClient, Mockito.never()).generateReply(anyString(), any());

        // 11b. DB retrieval failure -> 503 CHATBOT_DATA_UNAVAILABLE, skips Gemini, never reports 0
        Mockito.reset(adminChatbotGeminiClient);
        Mockito.when(adminChatbotGeminiClient.isConfigured()).thenReturn(true);
        try {
            Mockito.doThrow(new QueryTimeoutException("Simulated PostgreSQL failure"))
                    .when(adminOrganizationService).getSummary();

            mockMvc.perform(post("/api/admin/chatbot/message")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new ChatbotMessageRequest(
                                    "How many active organizations exist?", List.of(), "en"))))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.aiAvailable").value(true))
                    .andExpect(jsonPath("$.errorCode").value("CHATBOT_DATA_UNAVAILABLE"))
                    .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("temporary database retrieval error")));

            Mockito.verify(adminChatbotGeminiClient, Mockito.never()).generateReply(anyString(), any());
        } finally {
            Mockito.reset(adminOrganizationService);
        }
    }
}
