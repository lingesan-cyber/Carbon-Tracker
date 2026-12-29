package com.carbon.carbondet;

import com.carbon.carbondet.dto.LoginRequest;
import com.carbon.carbondet.dto.OrganizationEmployeeCreateRequest;
import com.carbon.carbondet.dto.OrganizationLoginRequest;
import com.carbon.carbondet.dto.OrganizationVerificationRegisterRequest;
import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.entity.*;
import com.carbon.carbondet.enums.*;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.service.EmailService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "carbon.upload.org-logo-dir=target/test-delete-org-logos",
        "carbon.upload.org-docs-dir=target/test-delete-org-docs"
})
class AdminOrganizationDeletionIntegrationTest extends AbstractIntegrationTest {

    private static final String ADMIN_EMAIL = "admin-del-test@carbon.local";
    private static final String SOLO_EMAIL = "solo-del-test@individual.com";
    private static final String ORG_ZERO_EMAIL = "zero@del-org.io";
    private static final String ORG_MULTI_EMAIL = "multi@del-org.io";
    private static final String ORG_KEEP_EMAIL = "keep@del-org.io";
    private static final String EMP_MULTI_1_EMAIL = "emp1@multi-del.io";
    private static final String EMP_MULTI_2_EMAIL = "emp2@multi-del.io";
    private static final String EMP_KEEP_EMAIL = "emp@keep-del.io";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationEmployeeRepository organizationEmployeeRepository;

    @MockitoSpyBean
    private OrganizationAuditLogRepository organizationAuditLogRepository;

    @Autowired
    private OrganizationDocumentRepository organizationDocumentRepository;

    @Autowired
    private OrganizationVerificationHistoryRepository organizationVerificationHistoryRepository;

    @Autowired
    private OrganizationPasswordResetTokenRepository organizationPasswordResetTokenRepository;

    @Autowired
    private GoalNotificationRepository goalNotificationRepository;

    @Autowired
    private WeeklyGoalProgressRepository weeklyGoalProgressRepository;

    @Autowired
    private GoalRepository goalRepository;

    @Autowired
    private UserBadgeRepository userBadgeRepository;

    @Autowired
    private BadgeRepository badgeRepository;

    @Autowired
    private RecommendationHistoryRepository recommendationHistoryRepository;

    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Autowired
    private SupportTicketHistoryRepository supportTicketHistoryRepository;

    @Autowired
    private SupportTicketReplyRepository supportTicketReplyRepository;

    @Autowired
    private SupportTicketRepository supportTicketRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EmissionFactorRepository emissionFactorRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private EmissionFactor transportFactor;
    private Badge firstBadge;

    @BeforeEach
    void setUp() {
        Mockito.reset(organizationAuditLogRepository);

        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        cleanupTestEntities();

        transportFactor = emissionFactorRepository.findAll().stream()
                .filter(f -> "TRANSPORTATION".equalsIgnoreCase(f.getCategory()))
                .findFirst()
                .orElseThrow();
        firstBadge = badgeRepository.findAll().stream().findFirst().orElseThrow();
    }

    @AfterEach
    void tearDown() {
        Mockito.reset(organizationAuditLogRepository);
    }

    private void cleanupTestEntities() {
        transactionTemplate.executeWithoutResult(status -> {
            organizationAuditLogRepository.deleteAll();
            organizationPasswordResetTokenRepository.deleteAll();
            organizationVerificationHistoryRepository.deleteAll();
            organizationDocumentRepository.deleteAll();
            goalNotificationRepository.deleteAll();
            weeklyGoalProgressRepository.deleteAll();
            goalRepository.deleteAll();
            activityLogRepository.deleteAll();
            userBadgeRepository.deleteAll();
            recommendationHistoryRepository.deleteAll();
            passwordResetTokenRepository.deleteAll();
            supportTicketHistoryRepository.deleteAll();
            supportTicketReplyRepository.deleteAll();
            supportTicketRepository.deleteAll();
            organizationEmployeeRepository.deleteAll();
            organizationRepository.deleteAll();

            List<Long> testUserIds = new java.util.ArrayList<>();
            for (String email : List.of(ADMIN_EMAIL, SOLO_EMAIL, EMP_MULTI_1_EMAIL, EMP_MULTI_2_EMAIL, EMP_KEEP_EMAIL)) {
                userRepository.findByEmail(email).ifPresent(u -> testUserIds.add(u.getId()));
            }
            if (!testUserIds.isEmpty()) {
                userRepository.deleteAllByIdIn(testUserIds);
            }
        });
    }

    private User createUser(String name, String email, Role role, String password) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        user.setActive(true);
        return userRepository.save(user);
    }

    private Organization registerAndApproveOrg(String name, String email, String industry, String password) throws Exception {
        byte[] pdfBytes = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.UTF_8);
        OrganizationVerificationRegisterRequest payload = new OrganizationVerificationRegisterRequest(
                name, name + " Ltd", "Private Limited", industry, null, null, null,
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
        org.setReviewedAt(OffsetDateTime.now());
        return organizationRepository.save(org);
    }

    private String loginUser(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private String loginOrg(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private Long addEmployeeViaApi(String orgToken, String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                name, email, "InitPass123!", "Engineering", "Analyst", "EMP-" + name, "Chennai", "India"))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("userId").asLong();
    }

    private void seedRichEmployeeAndOrgData(Organization org, List<User> employees, User admin) {
        OffsetDateTime now = OffsetDateTime.now();

        OrganizationPasswordResetToken orgToken = new OrganizationPasswordResetToken();
        orgToken.setOrganization(org);
        orgToken.setOtpHash("otp-hash");
        orgToken.setOtpExpiresAt(now.plusMinutes(15));
        orgToken.setResendAvailableAt(now.plusMinutes(1));
        orgToken.setCreatedAt(now);
        orgToken.setUpdatedAt(now);
        organizationPasswordResetTokenRepository.save(orgToken);

        OrganizationAuditLog audit = new OrganizationAuditLog();
        audit.setOrganization(org);
        audit.setActorAdmin(admin);
        audit.setActorEmail(admin.getEmail());
        audit.setActionType(OrganizationAuditAction.PROFILE_UPDATED);
        audit.setSummary("Admin updated test org profile");
        organizationAuditLogRepository.save(audit);

        GoalNotification orgNotif = new GoalNotification();
        orgNotif.setOrganization(org);
        orgNotif.setRecipientRole("ORGANIZATION");
        orgNotif.setCategory("ORGANIZATION");
        orgNotif.setTitle("Org Alert");
        orgNotif.setNotificationType("ORG_STATUS_UPDATED");
        orgNotif.setMessage("Organization verified.");
        orgNotif.setEventKey("org_del_test_" + org.getId());
        goalNotificationRepository.save(orgNotif);

        int idx = 0;
        for (User emp : employees) {
            idx++;
            ActivityLog activity = new ActivityLog();
            activity.setUser(emp);
            activity.setEmissionFactor(transportFactor);
            activity.setCategory(transportFactor.getCategory());
            activity.setActivityType(transportFactor.getActivityType());
            activity.setQuantity(BigDecimal.valueOf(25));
            activity.setUnit(transportFactor.getUnit());
            activity.setEmissionFactorSnapshot(transportFactor.getKgCo2ePerUnit());
            activity.setCo2eKg(new BigDecimal("42.50"));
            activity.setLogDate(LocalDate.now());
            activityLogRepository.save(activity);

            Goal goal = new Goal();
            goal.setUser(emp);
            goal.setTitle("Reduce Commute " + idx);
            goal.setTargetValue(new BigDecimal("100.00"));
            goal.setCurrentValue(new BigDecimal("42.50"));
            goal.setUnit("kg");
            goal.setStartDate(LocalDate.now().minusDays(7));
            goal.setEndDate(LocalDate.now().plusDays(23));
            goal.setStatus(GoalStatus.ACTIVE);
            Goal savedGoal = goalRepository.save(goal);

            WeeklyGoalProgress wgp = new WeeklyGoalProgress();
            wgp.setGoal(savedGoal);
            wgp.setWeekNumber(1);
            wgp.setWeekStartDate(LocalDate.now().minusDays(7));
            wgp.setWeekEndDate(LocalDate.now());
            wgp.setActualEmission(new BigDecimal("42.50"));
            wgp.setExpectedEmission(new BigDecimal("50.00"));
            wgp.setReductionPercentage(new BigDecimal("15.00"));
            weeklyGoalProgressRepository.save(wgp);

            GoalNotification userNotif = new GoalNotification();
            userNotif.setUser(emp);
            userNotif.setGoal(savedGoal);
            userNotif.setRecipientRole("USER");
            userNotif.setCategory("GOALS");
            userNotif.setNotificationType("GOAL_CREATED");
            userNotif.setMessage("Goal created");
            userNotif.setEventKey("goal_evt_" + emp.getId());
            goalNotificationRepository.save(userNotif);

            UserBadge ub = new UserBadge();
            ub.setUser(emp);
            ub.setBadge(firstBadge);
            userBadgeRepository.save(ub);

            RecommendationHistory rec = new RecommendationHistory();
            rec.setUser(emp);
            rec.setLanguage("en");
            rec.setStartDate(LocalDate.now().minusDays(7));
            rec.setEndDate(LocalDate.now());
            rec.setTotalEmissionsKg(new BigDecimal("42.50"));
            rec.setTotalActivitiesLogged(1L);
            rec.setTotalPotentialReductionKg(new BigDecimal("10.00"));
            rec.setTotalPotentialReductionPercentage(new BigDecimal("20.00"));
            rec.setAiSummary("Summary");
            rec.setRecommendationsCount(1);
            rec.setPayloadJson("[]");
            recommendationHistoryRepository.save(rec);

            PasswordResetToken prt = new PasswordResetToken();
            prt.setUser(emp);
            prt.setOtpHash("emp-otp-hash");
            prt.setOtpExpiresAt(now.plusMinutes(10));
            prt.setResendAvailableAt(now.plusMinutes(1));
            passwordResetTokenRepository.save(prt);

            SupportTicket ticket = new SupportTicket();
            ticket.setTicketNumber("TKT-DEL-" + emp.getId());
            ticket.setUser(emp);
            ticket.setSubject("Help needed " + idx);
            ticket.setCategory(TicketCategory.GENERAL_QUERY);
            ticket.setPriority(TicketPriority.MEDIUM);
            ticket.setDescription("Employee support query");
            ticket.setStatus(TicketStatus.OPEN);
            SupportTicket savedTicket = supportTicketRepository.save(ticket);

            SupportTicketReply reply = new SupportTicketReply();
            reply.setTicket(savedTicket);
            reply.setSender(emp);
            reply.setSenderRole(Role.USER);
            reply.setMessage("Follow up");
            supportTicketReplyRepository.save(reply);

            SupportTicketHistory history = new SupportTicketHistory();
            history.setTicket(savedTicket);
            history.setChangedBy(admin);
            history.setOldStatus(null);
            history.setNewStatus(TicketStatus.OPEN);
            history.setNote("Created");
            supportTicketHistoryRepository.save(history);
        }
    }

    @Test
    @DisplayName("Delete organization with 0 employees and verify authorization + summary update")
    void deleteOrganizationWithZeroEmployeesAndVerifyAuth() throws Exception {
        createUser("Admin", ADMIN_EMAIL, Role.ADMIN, "AdminPass123!");
        createUser("Solo User", SOLO_EMAIL, Role.USER, "SoloPass123!");
        Organization zeroOrg = registerAndApproveOrg("Zero Emp Org", ORG_ZERO_EMAIL, "Consulting", "OrgPass123!");
        Organization keepOrg = registerAndApproveOrg("Keep Org", ORG_KEEP_EMAIL, "Energy", "OrgPass123!");

        String adminToken = loginUser(ADMIN_EMAIL, "AdminPass123!");
        String soloToken = loginUser(SOLO_EMAIL, "SoloPass123!");
        String zeroOrgToken = loginOrg(ORG_ZERO_EMAIL, "OrgPass123!");

        // Unauthenticated and non-admin callers must be blocked
        mockMvc.perform(delete("/api/admin/organizations/" + zeroOrg.getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/organizations/" + zeroOrg.getId())
                        .header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/admin/organizations/" + zeroOrg.getId())
                        .header("Authorization", "Bearer " + zeroOrgToken))
                .andExpect(status().isForbidden());

        // Non-existent org returns 404
        mockMvc.perform(delete("/api/admin/organizations/999999")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        List<String> docKeys = organizationDocumentRepository
                .findAllByOrganizationIdOrderByUploadedAtAscIdAsc(zeroOrg.getId())
                .stream().map(OrganizationDocument::getStorageKey).toList();
        assertThat(docKeys).hasSize(2);
        for (String key : docKeys) {
            assertThat(Files.exists(Paths.get("target/test-delete-org-docs").resolve(key))).isTrue();
        }

        // Delete organization with zero employees
        mockMvc.perform(delete("/api/admin/organizations/" + zeroOrg.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedOrganizationId").value(zeroOrg.getId()))
                .andExpect(jsonPath("$.organizationName").value("Zero Emp Org"))
                .andExpect(jsonPath("$.deletedEmployeeCount").value(0));

        // Organization and all its owned rows and physical files are removed
        assertThat(organizationRepository.findById(zeroOrg.getId())).isEmpty();
        assertThat(organizationAuditLogRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(zeroOrg.getId())).isEmpty();
        assertThat(organizationDocumentRepository.findAllByOrganizationIdOrderByUploadedAtAscIdAsc(zeroOrg.getId())).isEmpty();
        assertThat(organizationVerificationHistoryRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(zeroOrg.getId())).isEmpty();
        for (String key : docKeys) {
            assertThat(Files.exists(Paths.get("target/test-delete-org-docs").resolve(key))).isFalse();
        }

        // Keep Org and Solo User remain untouched; summary reflects 1 org remaining
        assertThat(organizationRepository.findById(keepOrg.getId())).isPresent();
        assertThat(userRepository.findByEmail(SOLO_EMAIL)).isPresent();

        mockMvc.perform(get("/api/admin/organizations/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrganizations").value(1))
                .andExpect(jsonPath("$.activeOrganizations").value(1));
    }

    @Test
    @DisplayName("Delete organization with multiple employees removes all dependent data and isolates other orgs and individuals")
    void deleteOrganizationWithMultipleEmployeesCleansAllDependenciesAndPreservesOthers() throws Exception {
        User admin = createUser("Admin", ADMIN_EMAIL, Role.ADMIN, "AdminPass123!");
        User soloUser = createUser("Solo User", SOLO_EMAIL, Role.USER, "SoloPass123!");

        Organization targetOrg = registerAndApproveOrg("Multi Emp Org", ORG_MULTI_EMAIL, "CleanTech", "OrgPass123!");
        Organization keepOrg = registerAndApproveOrg("Keep Intact Org", ORG_KEEP_EMAIL, "Solar", "OrgPass123!");

        String adminToken = loginUser(ADMIN_EMAIL, "AdminPass123!");
        String targetOrgToken = loginOrg(ORG_MULTI_EMAIL, "OrgPass123!");
        String keepOrgToken = loginOrg(ORG_KEEP_EMAIL, "OrgPass123!");

        Long emp1Id = addEmployeeViaApi(targetOrgToken, "Emp One", EMP_MULTI_1_EMAIL);
        Long emp2Id = addEmployeeViaApi(targetOrgToken, "Emp Two", EMP_MULTI_2_EMAIL);
        Long keepEmpId = addEmployeeViaApi(keepOrgToken, "Keep Emp", EMP_KEEP_EMAIL);

        // Upload a logo for targetOrg
        byte[] minimalPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        mockMvc.perform(multipart("/api/admin/organizations/" + targetOrg.getId() + "/logo")
                        .file(new MockMultipartFile("file", "multi-logo.png", "image/png", minimalPng))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        targetOrg = organizationRepository.findById(targetOrg.getId()).orElseThrow();
        final Long targetOrgId = targetOrg.getId();
        String logoFileName = targetOrg.getLogoFileName();
        assertThat(logoFileName).isNotBlank();
        Path logoPath = Paths.get("target/test-delete-org-logos").resolve(logoFileName);
        assertThat(Files.exists(logoPath)).isTrue();

        User emp1 = userRepository.findById(emp1Id).orElseThrow();
        User emp2 = userRepository.findById(emp2Id).orElseThrow();
        User keepEmp = userRepository.findById(keepEmpId).orElseThrow();

        // Update emp1 password so emp1 also has a valid JWT prior to deletion
        emp1.setPasswordHash(passwordEncoder.encode("Emp1Pass123!"));
        emp1.setMustChangePassword(false);
        userRepository.save(emp1);
        String emp1JwtBeforeDelete = loginUser(EMP_MULTI_1_EMAIL, "Emp1Pass123!");

        // Seed all employee and organization dependent tables + activity for soloUser & keepOrg
        seedRichEmployeeAndOrgData(targetOrg, List.of(emp1, emp2), admin);
        seedRichEmployeeAndOrgData(keepOrg, List.of(keepEmp), admin);

        ActivityLog soloLog = new ActivityLog();
        soloLog.setUser(soloUser);
        soloLog.setEmissionFactor(transportFactor);
        soloLog.setCategory(transportFactor.getCategory());
        soloLog.setActivityType(transportFactor.getActivityType());
        soloLog.setQuantity(BigDecimal.TEN);
        soloLog.setUnit(transportFactor.getUnit());
        soloLog.setEmissionFactorSnapshot(transportFactor.getKgCo2ePerUnit());
        soloLog.setCo2eKg(new BigDecimal("15.00"));
        soloLog.setLogDate(LocalDate.now());
        activityLogRepository.save(soloLog);

        long emissionFactorsBefore = emissionFactorRepository.count();
        long badgesBefore = badgeRepository.count();

        // Confirm summary prior to deletion: 2 orgs, 3 employees, 127.50 kg total org emissions
        mockMvc.perform(get("/api/admin/organizations/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrganizations").value(2))
                .andExpect(jsonPath("$.totalOrganizationEmployees").value(3))
                .andExpect(jsonPath("$.totalOrganizationEmissionsKg").value(127.5));

        // Perform Permanent Deletion of targetOrg
        mockMvc.perform(delete("/api/admin/organizations/" + targetOrg.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedOrganizationId").value(targetOrg.getId()))
                .andExpect(jsonPath("$.deletedEmployeeCount").value(2));

        // Verify targetOrg, employees, and ALL dependent rows are gone
        assertThat(organizationRepository.findById(targetOrg.getId())).isEmpty();
        assertThat(organizationEmployeeRepository.findAllByOrganizationId(targetOrg.getId())).isEmpty();
        assertThat(userRepository.findById(emp1Id)).isEmpty();
        assertThat(userRepository.findById(emp2Id)).isEmpty();
        assertThat(activityLogRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(emp1Id)).isEmpty();
        assertThat(activityLogRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(emp2Id)).isEmpty();
        assertThat(goalRepository.findAllByUserIdOrderByStartDateDesc(emp1Id)).isEmpty();
        assertThat(goalRepository.findAllByUserIdOrderByStartDateDesc(emp2Id)).isEmpty();
        assertThat(userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(emp1Id)).isEmpty();
        assertThat(recommendationHistoryRepository.findAllByUserIdOrderByCreatedAtDesc(emp1Id)).isEmpty();
        assertThat(organizationAuditLogRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(targetOrg.getId())).isEmpty();
        assertThat(organizationDocumentRepository.findAllByOrganizationIdOrderByUploadedAtAscIdAsc(targetOrg.getId())).isEmpty();
        assertThat(organizationVerificationHistoryRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(targetOrg.getId())).isEmpty();
        assertThat(organizationPasswordResetTokenRepository.findAll())
                .noneMatch(t -> t.getOrganization() != null && targetOrgId.equals(t.getOrganization().getId()));
        assertThat(goalNotificationRepository.findNotificationResponsesByUserId(emp1Id)).isEmpty();
        assertThat(goalNotificationRepository.findNotificationResponsesByUserId(emp2Id)).isEmpty();
        assertThat(supportTicketRepository.findAll())
                .noneMatch(t -> t.getUser() != null && (emp1Id.equals(t.getUser().getId()) || emp2Id.equals(t.getUser().getId())));
        assertThat(Files.exists(logoPath)).isFalse();

        // Deleted employee cannot log in, and prior JWT is rejected; deleted org cannot log in
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(EMP_MULTI_1_EMAIL, "Emp1Pass123!"))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + emp1JwtBeforeDelete))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(ORG_MULTI_EMAIL, "OrgPass123!"))))
                .andExpect(status().isUnauthorized());

        // Global reference data, Solo individual user, and Keep Org + its employee + its audit logs remain intact
        assertThat(emissionFactorRepository.count()).isEqualTo(emissionFactorsBefore);
        assertThat(badgeRepository.count()).isEqualTo(badgesBefore);
        assertThat(userRepository.findByEmail(SOLO_EMAIL)).isPresent();
        assertThat(activityLogRepository.countByUserId(soloUser.getId())).isEqualTo(1);
        assertThat(organizationRepository.findById(keepOrg.getId())).isPresent();
        assertThat(organizationEmployeeRepository.countByOrganizationId(keepOrg.getId())).isEqualTo(1);
        assertThat(userRepository.findById(keepEmpId)).isPresent();
        assertThat(activityLogRepository.countByUserId(keepEmpId)).isEqualTo(1);
        assertThat(organizationAuditLogRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(keepOrg.getId())).isNotEmpty();

        // Summary stats updated accurately (1 org, 1 employee, 42.50 kg)
        mockMvc.perform(get("/api/admin/organizations/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrganizations").value(1))
                .andExpect(jsonPath("$.activeOrganizations").value(1))
                .andExpect(jsonPath("$.totalOrganizationEmployees").value(1))
                .andExpect(jsonPath("$.totalOrganizationEmissionsKg").value(42.5));

        // Remaining organization & employee can still authenticate
        loginOrg(ORG_KEEP_EMAIL, "OrgPass123!");
        loginUser(SOLO_EMAIL, "SoloPass123!");
    }

    @Test
    @DisplayName("Transaction rolls back completely if permanent deletion fails mid-transaction")
    void permanentDeleteRollsBackOnFailure() throws Exception {
        User admin = createUser("Admin", ADMIN_EMAIL, Role.ADMIN, "AdminPass123!");
        Organization targetOrg = registerAndApproveOrg("Rollback Org", ORG_MULTI_EMAIL, "CleanTech", "OrgPass123!");
        String adminToken = loginUser(ADMIN_EMAIL, "AdminPass123!");
        String orgToken = loginOrg(ORG_MULTI_EMAIL, "OrgPass123!");

        Long empId = addEmployeeViaApi(orgToken, "Rollback Emp", EMP_MULTI_1_EMAIL);
        User emp = userRepository.findById(empId).orElseThrow();
        seedRichEmployeeAndOrgData(targetOrg, List.of(emp), admin);

        // Simulate failure during the final audit log deletion step
        Mockito.doThrow(new RuntimeException("Simulated failure deleting audit logs"))
                .when(organizationAuditLogRepository)
                .deleteAllByOrganizationId(targetOrg.getId());

        mockMvc.perform(delete("/api/admin/organizations/" + targetOrg.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value("An unexpected internal error occurred"))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("Simulated failure deleting audit logs"))));

        // Everything must be rolled back intact
        assertThat(organizationRepository.findById(targetOrg.getId())).isPresent();
        assertThat(organizationEmployeeRepository.countByOrganizationId(targetOrg.getId())).isEqualTo(1);
        assertThat(userRepository.findById(empId)).isPresent();
        assertThat(activityLogRepository.countByUserId(empId)).isEqualTo(1);
        assertThat(goalRepository.findAllByUserIdOrderByStartDateDesc(empId)).hasSize(1);
        assertThat(organizationAuditLogRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(targetOrg.getId())).isNotEmpty();
    }
}
