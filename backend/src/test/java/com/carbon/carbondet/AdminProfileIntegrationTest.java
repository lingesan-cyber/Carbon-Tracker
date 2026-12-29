package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.NotificationService;
import com.fasterxml.jackson.databind.JsonNode;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "carbon.upload.admin-avatar-dir=target/test-admin-avatars",
        "carbon.upload.org-docs-dir=target/test-admin-profile-org-docs"
})
class AdminProfileIntegrationTest extends AbstractIntegrationTest {

    private static final String ADMIN_EMAIL = "admin-prof-test@carbon.local";
    private static final String SOLO_EMAIL = "solo-prof-test@individual.com";
    private static final String ORG_EMAIL = "org-prof-test@org.io";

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
    private OrganizationAuditLogRepository auditLogRepository;

    @Autowired
    private OrganizationDocumentRepository documentRepository;

    @Autowired
    private OrganizationVerificationHistoryRepository historyRepository;

    @Autowired
    private OrganizationPasswordResetTokenRepository orgResetTokenRepository;

    @Autowired
    private OrganizationEmployeeRepository employeeRepository;

    @Autowired
    private GoalNotificationRepository goalNotificationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    @BeforeEach
    void setUp() {
        Mockito.reset(emailService);
        Mockito.when(emailService.sendAdminOrganizationVerificationRequestEmail(any())).thenReturn(true);
        Mockito.when(emailService.sendOrganizationApprovedEmail(any())).thenReturn(true);

        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        cleanUpTestData();
    }

    @AfterEach
    void tearDown() {
        cleanUpTestData();
    }

    private void cleanUpTestData() {
        transactionTemplate.executeWithoutResult(status -> {
            auditLogRepository.deleteAll();
            historyRepository.deleteAll();
            documentRepository.deleteAll();
            orgResetTokenRepository.deleteAll();
            goalNotificationRepository.deleteAll();
            employeeRepository.deleteAll();
            organizationRepository.deleteAll();
            for (String email : List.of(ADMIN_EMAIL, SOLO_EMAIL)) {
                userRepository.findByEmail(email).ifPresent(userRepository::delete);
            }
        });
    }

    private User seedUser(String name, String email, Role role, String password) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(password));
        u.setRole(role);
        u.setActive(true);
        return userRepository.save(u);
    }

    private String loginUser(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @Test
    @DisplayName("Admin Profile & Settings: RBAC, profile edit, photo upload, password change, preferences, and real audit activity")
    void adminProfileFullWorkflowAndSecurity() throws Exception {
        User admin = seedUser("Original Admin", ADMIN_EMAIL, Role.ADMIN, "AdminPass123!");
        seedUser("Solo User", SOLO_EMAIL, Role.USER, "SoloPass123!");

        byte[] pdfBytes = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.UTF_8);
        OrganizationVerificationRegisterRequest orgReq = new OrganizationVerificationRegisterRequest(
                "Profile Test Org", "Profile Test Org Ltd", "Private Limited", "CleanTech",
                null, null, null, "11–50 employees", "Jane Doe", "Director",
                ORG_EMAIL, "+91 9876543210", null, "India", "Tamil Nadu", "Chennai", "600001",
                "10 Green St", "OrgPass123!", "OrgPass123!", true, "en"
        );
        mockMvc.perform(multipart("/api/org/auth/register")
                        .file(new MockMultipartFile("application", "app.json", MediaType.APPLICATION_JSON_VALUE,
                                objectMapper.writeValueAsBytes(orgReq)))
                        .file(new MockMultipartFile("registrationCertificate", "cert.pdf", "application/pdf", pdfBytes))
                        .file(new MockMultipartFile("addressProof", "addr.pdf", "application/pdf", pdfBytes)))
                .andExpect(status().isCreated());

        Organization org = organizationRepository.findByEmailIgnoreCase(ORG_EMAIL).orElseThrow();
        org.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        organizationRepository.save(org);

        MvcResult orgLoginRes = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(ORG_EMAIL, "OrgPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String orgToken = objectMapper.readTree(orgLoginRes.getResponse().getContentAsString()).get("token").asText();
        String soloToken = loginUser(SOLO_EMAIL, "SoloPass123!");
        String adminToken = loginUser(ADMIN_EMAIL, "AdminPass123!");

        // 1. Authorization isolation: unauthenticated -> 401; USER and ORGANIZATION -> 403
        mockMvc.perform(get("/api/admin/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/profile").header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/profile")
                        .header("Authorization", "Bearer " + soloToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminProfileUpdateRequest("Hack Name", null))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/profile").header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isForbidden());

        // 2. Load authenticated Admin Profile (verifies real DB data + recorded lastLoginAt, no passwordHash)
        MvcResult getRes = mockMvc.perform(get("/api/admin/profile")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(admin.getId()))
                .andExpect(jsonPath("$.name").value("Original Admin"))
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.lastLoginAt").isNotEmpty())
                .andExpect(jsonPath("$.preferences.adminEmailNotifications").value(true))
                .andExpect(jsonPath("$.preferences.adminInAppNotifications").value(true))
                .andExpect(jsonPath("$.preferences.securityAlertsNotifications").value(true))
                .andReturn();
        assertThat(getRes.getResponse().getContentAsString()).doesNotContain("passwordHash");

        // 3. Invalid profile update rejected; valid name & phone persisted across refresh
        mockMvc.perform(put("/api/admin/profile")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"phone\":\"invalid!\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/profile")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminProfileUpdateRequest("Updated Lead Admin", "+91 98765 43210"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Lead Admin"))
                .andExpect(jsonPath("$.phone").value("+91 98765 43210"))
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(get("/api/admin/profile").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Lead Admin"))
                .andExpect(jsonPath("$.phone").value("+91 98765 43210"));

        // 4. Profile Photo validation, upload, fetch, and delete
        mockMvc.perform(multipart("/api/admin/profile/photo")
                        .file(new MockMultipartFile("file", "bad.txt", "text/plain", "hello".getBytes()))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        byte[] minimalPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        mockMvc.perform(multipart("/api/admin/profile/photo")
                        .file(new MockMultipartFile("file", "avatar.png", "image/png", minimalPng))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfilePhoto").value(true));

        String storedPhotoKey = userRepository.findById(admin.getId()).orElseThrow().getProfilePhotoFileName();
        assertThat(Files.exists(Paths.get("target/test-admin-avatars").resolve(storedPhotoKey))).isTrue();

        mockMvc.perform(get("/api/admin/profile/photo").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(minimalPng));

        mockMvc.perform(delete("/api/admin/profile/photo").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasProfilePhoto").value(false));
        assertThat(Files.exists(Paths.get("target/test-admin-avatars").resolve(storedPhotoKey))).isFalse();

        // 5. Preferences persistence (language + notifications) & mandatory security alert preservation
        mockMvc.perform(patch("/api/admin/profile/preferences")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new AdminPreferencesUpdateRequest("ta", false, false, false, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("ta"))
                .andExpect(jsonPath("$.preferences.adminEmailNotifications").value(false))
                .andExpect(jsonPath("$.preferences.adminInAppNotifications").value(false))
                .andExpect(jsonPath("$.preferences.orgVerificationNotifications").value(false))
                .andExpect(jsonPath("$.preferences.supportTicketNotifications").value(true))
                .andExpect(jsonPath("$.preferences.securityAlertsNotifications").value(true));

        // Optional in-app org notification is suppressed when admin opted out
        long notifsBeforeOptional = goalNotificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(admin.getId(), "ADMIN");
        notificationService.notifyAdmins(
                "ORGANIZATIONS", "ADMIN_ORG_STATUS", "Optional Org Alert", "Should be suppressed",
                null, Map.of(), "ORGANIZATION", org.getId(), "/admin/organizations", "opt_supp_" + System.currentTimeMillis());
        assertThat(goalNotificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(admin.getId(), "ADMIN"))
                .isEqualTo(notifsBeforeOptional);

        // 6. Security: Change Password validation, DB persistence, session continuity & mandatory security alert
        mockMvc.perform(put("/api/admin/profile/password")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest("WrongPass123!", "NewAdminPass123!", "NewAdminPass123!"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/profile/password")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest("AdminPass123!", "NewAdminPass123!", "NewAdminPass123!"))))
                .andExpect(status().isNoContent());

        // Mandatory ACCOUNT_SECURITY notification is delivered even with adminInAppNotifications = false
        assertThat(goalNotificationRepository.countByUserIdAndRecipientRoleAndIsReadFalse(admin.getId(), "ADMIN"))
                .isEqualTo(notifsBeforeOptional + 1);

        // Existing token still works cleanly after password change; new password authenticates and retains preferredLanguage="ta"
        mockMvc.perform(get("/api/admin/profile").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("ta"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(ADMIN_EMAIL, "AdminPass123!"))))
                .andExpect(status().isUnauthorized());

        MvcResult reLoginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(ADMIN_EMAIL, "NewAdminPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredLanguage").value("ta"))
                .andReturn();
        String newAdminToken = objectMapper.readTree(reLoginRes.getResponse().getContentAsString()).get("token").asText();

        // 7. Perform an admin audit action and confirm real activity appears in recentActivity
        mockMvc.perform(put("/api/admin/organizations/" + org.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + newAdminToken))
                .andExpect(status().isOk());

        MvcResult afterAuditRes = mockMvc.perform(get("/api/admin/profile")
                        .header("Authorization", "Bearer " + newAdminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode activity = objectMapper.readTree(afterAuditRes.getResponse().getContentAsString()).get("recentActivity");
        assertThat(activity.isArray()).isTrue();
        assertThat(activity.size()).isGreaterThanOrEqualTo(1);
        assertThat(afterAuditRes.getResponse().getContentAsString()).contains("ORGANIZATION_DEACTIVATED", "Profile Test Org");
    }
}
