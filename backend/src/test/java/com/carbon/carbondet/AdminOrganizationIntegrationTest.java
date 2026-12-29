package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.EmissionFactor;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.service.EmailService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "carbon.upload.org-logo-dir=target/test-admin-org-logos")
class AdminOrganizationIntegrationTest extends AbstractIntegrationTest {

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
    private OrganizationPasswordResetTokenRepository orgResetTokenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ActivityLogRepository activityLogRepository;

    @Autowired
    private EmissionFactorRepository emissionFactorRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailService emailService;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private EmissionFactor transportFactor;
    private EmissionFactor energyFactor;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        organizationAuditLogRepository.deleteAll();
        orgResetTokenRepository.deleteAll();
        organizationEmployeeRepository.deleteAll();
        organizationRepository.deleteAll();
        activityLogRepository.deleteAll();

        for (String email : new String[]{
                "admin-org-test@carbon.local",
                "solo-admin-test@individual.com",
                "emp-a@alpha.io",
                "emp-b@beta.io"
        }) {
            userRepository.findByEmail(email).ifPresent(userRepository::delete);
        }

        transportFactor = emissionFactorRepository.findAll().stream()
                .filter(f -> "TRANSPORTATION".equalsIgnoreCase(f.getCategory()))
                .findFirst()
                .orElseThrow();
        energyFactor = emissionFactorRepository.findAll().stream()
                .filter(f -> "ENERGY".equalsIgnoreCase(f.getCategory()))
                .findFirst()
                .orElseThrow();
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

    @Test
    @DisplayName("Admin Organization Management: summary, filters, details, edit, Option A status, audit logs, and security isolation")
    void adminOrganizationFullWorkflowAndSecurity() throws Exception {
        // Seed System Admin + standalone Individual User
        User admin = new User();
        admin.setName("System Admin");
        admin.setEmail("admin-org-test@carbon.local");
        admin.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        userRepository.save(admin);

        User soloUser = new User();
        soloUser.setName("Solo User");
        soloUser.setEmail("solo-admin-test@individual.com");
        soloUser.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        soloUser.setRole(Role.USER);
        soloUser.setActive(true);
        userRepository.save(soloUser);

        // Register Org Alpha & Org Beta (and mark approved for admin management workflow testing)
        registerApprovedTestOrg("Alpha Green", "alpha@alpha.io", "OrgPass123!");
        registerApprovedTestOrg("Beta Solar", "beta@beta.io", "OrgPass123!");

        Organization alpha = organizationRepository.findByEmailIgnoreCase("alpha@alpha.io").orElseThrow();
        Organization beta = organizationRepository.findByEmailIgnoreCase("beta@beta.io").orElseThrow();
        alpha.setIndustry("CleanTech");
        beta.setIndustry("Energy");
        organizationRepository.save(alpha);
        organizationRepository.save(beta);

        String adminToken = loginUser("admin-org-test@carbon.local", "AdminPass123!");
        String soloToken = loginUser("solo-admin-test@individual.com", "SoloPass123!");
        String alphaOrgToken = loginOrg("alpha@alpha.io", "OrgPass123!");

        // Create 1 employee under Alpha & 1 under Beta + log distinct activities
        MvcResult empARes = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + alphaOrgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Alice Alpha", "emp-a@alpha.io", "EmpPass123!",
                                "Engineering", "Lead", "EMP-A1", "Chennai", "India"))))
                .andExpect(status().isCreated())
                .andReturn();
        Long empAUserId = objectMapper.readTree(empARes.getResponse().getContentAsString()).get("userId").asLong();

        String betaOrgToken = loginOrg("beta@beta.io", "OrgPass123!");
        MvcResult empBRes = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + betaOrgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Bob Beta", "emp-b@beta.io", "EmpPass123!",
                                "Ops", "Engineer", "EMP-B1", "Pune", "India"))))
                .andExpect(status().isCreated())
                .andReturn();
        Long empBUserId = objectMapper.readTree(empBRes.getResponse().getContentAsString()).get("userId").asLong();

        ActivityLog logA = new ActivityLog();
        logA.setUser(userRepository.findById(empAUserId).orElseThrow());
        logA.setEmissionFactor(transportFactor);
        logA.setCategory(transportFactor.getCategory());
        logA.setActivityType(transportFactor.getActivityType());
        logA.setQuantity(BigDecimal.valueOf(50));
        logA.setUnit(transportFactor.getUnit());
        logA.setEmissionFactorSnapshot(transportFactor.getKgCo2ePerUnit());
        logA.setCo2eKg(new BigDecimal("120.50"));
        logA.setLogDate(LocalDate.now());
        activityLogRepository.save(logA);

        ActivityLog logB = new ActivityLog();
        logB.setUser(userRepository.findById(empBUserId).orElseThrow());
        logB.setEmissionFactor(energyFactor);
        logB.setCategory(energyFactor.getCategory());
        logB.setActivityType(energyFactor.getActivityType());
        logB.setQuantity(BigDecimal.valueOf(20));
        logB.setUnit(energyFactor.getUnit());
        logB.setEmissionFactorSnapshot(energyFactor.getKgCo2ePerUnit());
        logB.setCo2eKg(new BigDecimal("30.00"));
        logB.setLogDate(LocalDate.now());
        activityLogRepository.save(logB);

        ArgumentCaptor<EmailService.EmployeeCredentialEmailData> credCaptor =
                ArgumentCaptor.forClass(EmailService.EmployeeCredentialEmailData.class);
        Mockito.verify(emailService, Mockito.times(2)).sendEmployeeCredentialsEmail(credCaptor.capture());
        String empATempPass = credCaptor.getAllValues().get(0).temporaryPassword();

        String empATempToken = loginUser("emp-a@alpha.io", empATempPass);
        mockMvc.perform(put("/api/users/change-password")
                        .header("Authorization", "Bearer " + empATempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest(empATempPass, "EmpPass123!", "EmpPass123!"))))
                .andExpect(status().isNoContent());

        String empAToken = loginUser("emp-a@alpha.io", "EmpPass123!");

        // 1. Security checks: unauthenticated -> 401; non-admin (solo user, employee, org admin) -> 403
        mockMvc.perform(get("/api/admin/organizations/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/organizations").header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/organizations").header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/organizations/" + alpha.getId()).header("Authorization", "Bearer " + alphaOrgToken))
                .andExpect(status().isForbidden());

        // 2. Admin Summary & Listing with search, industry filter, sorting, and pagination
        mockMvc.perform(get("/api/admin/organizations/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalOrganizations").value(2))
                .andExpect(jsonPath("$.activeOrganizations").value(2))
                .andExpect(jsonPath("$.inactiveOrganizations").value(0))
                .andExpect(jsonPath("$.totalOrganizationEmployees").value(2))
                .andExpect(jsonPath("$.totalOrganizationEmissionsKg").value(150.5));

        mockMvc.perform(get("/api/admin/organizations")
                        .param("search", "alpha@alpha.io")
                        .param("industry", "CleanTech")
                        .param("sortBy", "organizationName")
                        .param("sortDir", "asc")
                        .param("page", "0")
                        .param("size", "5")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].organizationName").value("Alpha Green"))
                .andExpect(jsonPath("$.content[0].totalEmissionsKg").value(120.5));

        // 3. Organization Details, Employees isolation, and scoped Analytics
        mockMvc.perform(get("/api/admin/organizations/" + alpha.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.organizationName").value("Alpha Green"))
                .andExpect(jsonPath("$.analytics.totalEmissionsKg").value(120.5))
                .andExpect(jsonPath("$.inactiveEmployeeCount").value(0));

        mockMvc.perform(get("/api/admin/organizations/" + alpha.getId() + "/employees")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("emp-a@alpha.io"));

        // Cross-org employee detail check: Beta's employee requested under Alpha's org -> 404
        mockMvc.perform(get("/api/admin/organizations/" + alpha.getId() + "/employees/" + empBUserId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // Scoped Analytics check
        mockMvc.perform(get("/api/admin/organizations/" + beta.getId() + "/analytics")
                        .param("period", "MONTHLY")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEmissionsKg").value(30.0));

        // 4. Admin Edit Organization Profile & Logo Upload
        mockMvc.perform(put("/api/admin/organizations/" + alpha.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationProfileUpdateRequest(
                                "Alpha Green Global",
                                "admin-contact@alpha.io",
                                "+1-555-0100",
                                "https://alpha.io",
                                "Bengaluru, India",
                                "CleanTech"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").value("Alpha Green Global"))
                .andExpect(jsonPath("$.contactEmail").value("admin-contact@alpha.io"));

        byte[] minimalPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        mockMvc.perform(multipart("/api/admin/organizations/" + alpha.getId() + "/logo")
                        .file(new MockMultipartFile("file", "alpha-logo.png", "image/png", minimalPng))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(true));

        mockMvc.perform(get("/api/admin/organizations/" + alpha.getId() + "/logo")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().bytes(minimalPng));

        // 5. Option A: Admin Deactivate -> blocks Org A AND Alpha's linked employees dynamically, preserves all data
        mockMvc.perform(put("/api/admin/organizations/" + alpha.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        // Org A login & token blocked
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("alpha@alpha.io", "OrgPass123!"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/org/profile").header("Authorization", "Bearer " + alphaOrgToken))
                .andExpect(status().isUnauthorized());

        // Linked Employee (Alice) login & existing token blocked under Option A
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("emp-a@alpha.io", "EmpPass123!"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/profile").header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isUnauthorized());

        // Non-org standalone individual user & Org B remain completely unaffected
        loginUser("solo-admin-test@individual.com", "SoloPass123!");
        loginOrg("beta@beta.io", "OrgPass123!");

        // Historical DB records & individual user active flag untouched
        assertThat(userRepository.findById(empAUserId).orElseThrow().isActive()).isTrue();
        assertThat(activityLogRepository.countByUserId(empAUserId)).isEqualTo(1);
        assertThat(organizationEmployeeRepository.countByOrganizationId(alpha.getId())).isEqualTo(1);

        // 6. Admin Activate -> restores Org A & Alice access immediately
        mockMvc.perform(put("/api/admin/organizations/" + alpha.getId() + "/activate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        loginOrg("alpha@alpha.io", "OrgPass123!");
        loginUser("emp-a@alpha.io", "EmpPass123!");

        // 7. Audit History contains all tracked events without exposing secrets
        MvcResult auditRes = mockMvc.perform(get("/api/admin/organizations/" + alpha.getId() + "/audit-logs")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode logs = objectMapper.readTree(auditRes.getResponse().getContentAsString());
        assertThat(logs.size()).isGreaterThanOrEqualTo(5);
        assertThat(auditRes.getResponse().getContentAsString()).contains(
                "VERIFICATION_SUBMITTED",
                "PROFILE_UPDATED",
                "LOGO_UPDATED",
                "ORGANIZATION_DEACTIVATED",
                "ORGANIZATION_ACTIVATED"
        );
        assertThat(auditRes.getResponse().getContentAsString()).doesNotContain("passwordHash");
    }
}
