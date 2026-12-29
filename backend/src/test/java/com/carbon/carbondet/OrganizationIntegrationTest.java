package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.EmissionFactor;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "carbon.upload.org-logo-dir=target/test-org-logos")
class OrganizationIntegrationTest extends AbstractIntegrationTest {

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
    private EmissionFactor foodFactor;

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
        userRepository.findByEmail("emp1@acme.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("emp2@acme.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("empb@globex.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("solo@individual.com").ifPresent(userRepository::delete);
        userRepository.findByEmail("orgtestadmin@carbon.local").ifPresent(userRepository::delete);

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

    private String loginOrg(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(email, password))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ORGANIZATION"))
                .andExpect(jsonPath("$.accountType").value("ORGANIZATION"))
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private String loginIndividual(String email, String password) throws Exception {
        LoginRequest req = new LoginRequest(email, password);
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private void registerTestOrg(String name, String email, String password, int expectedStatus, boolean approve) throws Exception {
        byte[] pdfBytes = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        OrganizationVerificationRegisterRequest payload = new OrganizationVerificationRegisterRequest(
                name, name + " Corp", "Private Limited", "Clean Technology", null, null, null,
                "51–200 employees", "Contact Person", "Manager", email, "+91 9876543210", null,
                "India", "Tamil Nadu", "Chennai", "600001", "100 Green Way", password, password, true, "en"
        );
        var resultActions = mockMvc.perform(multipart("/api/org/auth/register")
                        .file(new MockMultipartFile("application", "app.json", MediaType.APPLICATION_JSON_VALUE,
                                objectMapper.writeValueAsBytes(payload)))
                        .file(new MockMultipartFile("registrationCertificate", "cert.pdf", "application/pdf", pdfBytes))
                        .file(new MockMultipartFile("addressProof", "addr.pdf", "application/pdf", pdfBytes)))
                .andExpect(status().is(expectedStatus));
        if (expectedStatus == 201) {
            resultActions
                    .andExpect(jsonPath("$.organizationName").value(name))
                    .andExpect(jsonPath("$.role").value("ORGANIZATION"));
            if (approve) {
                Organization org = organizationRepository.findByEmailIgnoreCase(email).orElseThrow();
                org.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
                organizationRepository.save(org);
            }
        }
    }

    private void insertActivity(User user, EmissionFactor factor, double co2eKg) {
        ActivityLog log = new ActivityLog();
        log.setUser(user);
        log.setEmissionFactor(factor);
        log.setCategory(factor.getCategory());
        log.setActivityType(factor.getActivityType());
        log.setQuantity(BigDecimal.TEN);
        log.setUnit(factor.getUnit());
        log.setLogDate(LocalDate.now());
        log.setEmissionFactorSnapshot(factor.getKgCo2ePerUnit());
        log.setCo2eKg(BigDecimal.valueOf(co2eKg));
        activityLogRepository.save(log);
    }

    @Test
    @DisplayName("Org Auth, Employee Lifecycle, Individual Sign-In with Org Name, and Analytics Isolation")
    void fullOrganizationModuleEndToEnd() throws Exception {
        // 1. Register Organization A and Organization B
        registerTestOrg("Acme Eco Corp", "admin@acme.com", "OrgPass123!", 201, true);

        // Duplicate org email rejected
        registerTestOrg("Duplicate Corp", "admin@acme.com", "OrgPass123!", 409, false);

        registerTestOrg("Globex Green", "admin@globex.com", "Globex123!", 201, true);

        String orgAToken = loginOrg("admin@acme.com", "OrgPass123!");
        String orgBToken = loginOrg("admin@globex.com", "Globex123!");

        // 2. Organization A creates Employee 1 and Employee 2; Org B creates Employee B1
        MvcResult emp1Res = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Alice Employee", "emp1@acme.com", null,
                                "Engineering", "Developer", "EMP-01", "Chennai", "India"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationName").value("Acme Eco Corp"))
                .andReturn();
        JsonNode emp1Json = objectMapper.readTree(emp1Res.getResponse().getContentAsString());
        long emp1AssocId = emp1Json.get("id").asLong();
        long emp1UserId = emp1Json.get("userId").asLong();

        MvcResult emp2Res = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Bob Employee", "emp2@acme.com", null,
                                "Operations", "Analyst", "EMP-02", "Bengaluru", "India"))))
                .andExpect(status().isCreated())
                .andReturn();
        long emp2AssocId = objectMapper.readTree(emp2Res.getResponse().getContentAsString()).get("id").asLong();
        long emp2UserId = objectMapper.readTree(emp2Res.getResponse().getContentAsString()).get("userId").asLong();

        MvcResult empBRes = mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Charlie Globex", "empb@globex.com", null,
                                "Sales", "Rep", "GLX-01", "Mumbai", "India"))))
                .andExpect(status().isCreated())
                .andReturn();
        long empBUserId = objectMapper.readTree(empBRes.getResponse().getContentAsString()).get("userId").asLong();

        ArgumentCaptor<EmailService.EmployeeCredentialEmailData> credCaptor =
                ArgumentCaptor.forClass(EmailService.EmployeeCredentialEmailData.class);
        verify(emailService, org.mockito.Mockito.times(3)).sendEmployeeCredentialsEmail(credCaptor.capture());
        String emp1TempPassword = credCaptor.getAllValues().get(0).temporaryPassword();
        String emp2TempPassword = credCaptor.getAllValues().get(1).temporaryPassword();

        // 3. Employee 1 signs in with temp password -> mustChangePassword=true -> sets new password -> sees Org Name
        MvcResult empTempLoginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("emp1@acme.com", emp1TempPassword))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mustChangePassword").value(true))
                .andReturn();
        String emp1TempToken = objectMapper.readTree(empTempLoginRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(put("/api/users/change-password")
                        .header("Authorization", "Bearer " + emp1TempToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest(emp1TempPassword, "EmpPass123!", "EmpPass123!"))))
                .andExpect(status().isNoContent());

        MvcResult empLoginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("emp1@acme.com", "EmpPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.mustChangePassword").value(false))
                .andExpect(jsonPath("$.organizationName").value("Acme Eco Corp"))
                .andReturn();
        String emp1Token = objectMapper.readTree(empLoginRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").value("Acme Eco Corp"));

        // 4. Create Unassociated Individual User & Admin User with activities to verify zero data leakage
        RegisterRequest soloReq = new RegisterRequest();
        soloReq.setName("Solo Individual");
        soloReq.setEmail("solo@individual.com");
        soloReq.setPassword("SoloPass123!");
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(soloReq)))
                .andExpect(status().isCreated());
        String soloToken = loginIndividual("solo@individual.com", "SoloPass123!");

        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").doesNotExist());

        User adminUser = new User();
        adminUser.setName("Platform Admin");
        adminUser.setEmail("orgtestadmin@carbon.local");
        adminUser.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        adminUser.setRole(Role.ADMIN);
        adminUser.setActive(true);
        adminUser = userRepository.save(adminUser);
        String adminToken = loginIndividual("orgtestadmin@carbon.local", "AdminPass123!");

        // Insert activities for all users
        User emp1 = userRepository.findById(emp1UserId).orElseThrow();
        User emp2 = userRepository.findById(emp2UserId).orElseThrow();
        User empB = userRepository.findById(empBUserId).orElseThrow();
        User solo = userRepository.findByEmail("solo@individual.com").orElseThrow();

        insertActivity(emp1, transportFactor, 20.0);
        insertActivity(emp1, energyFactor, 10.0); // emp1 total = 30.0
        insertActivity(emp2, foodFactor, 5.0);     // emp2 total = 5.0
        insertActivity(empB, transportFactor, 500.0); // Org B -> must NOT leak into Org A
        insertActivity(solo, energyFactor, 300.0);    // Unassociated -> must NOT leak into Org A
        insertActivity(adminUser, foodFactor, 1000.0); // Admin -> must NOT leak into Org A

        // 5. Verify Organization A Analytics calculates strictly Org A's employees (30 + 5 = 35.0)
        mockMvc.perform(get("/api/org/analytics")
                        .param("period", "MONTHLY")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEmployees").value(2))
                .andExpect(jsonPath("$.totalEmissionsKg").value(35.0))
                .andExpect(jsonPath("$.averageEmissionsPerEmployeeKg").value(17.5))
                .andExpect(jsonPath("$.highestEmissionEmployee.name").value("Alice Employee"))
                .andExpect(jsonPath("$.highestEmissionEmployee.totalEmissionsKg").value(30.0))
                .andExpect(jsonPath("$.lowestEmissionEmployee.name").value("Bob Employee"))
                .andExpect(jsonPath("$.lowestEmissionEmployee.totalEmissionsKg").value(5.0))
                .andExpect(jsonPath("$.employeeEmissions.length()").value(2));

        // 6. Security Checks: Cross-org, Employee->Org, Org->Individual, Org->Admin, Admin->Org
        // Org B cannot access Org A employee or filter Org A analytics by emp1UserId
        mockMvc.perform(get("/api/org/employees/" + emp1AssocId)
                        .header("Authorization", "Bearer " + orgBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/org/analytics")
                        .param("employeeUserId", String.valueOf(emp1UserId))
                        .header("Authorization", "Bearer " + orgBToken))
                .andExpect(status().isForbidden());

        // Employee & Individual user blocked from /api/org/**
        mockMvc.perform(get("/api/org/employees")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/org/analytics")
                        .header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isForbidden());

        // Organization account blocked from Individual endpoints and Admin endpoints
        mockMvc.perform(get("/api/dashboard")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isForbidden());

        // Admin still accesses Admin endpoints, and is blocked from Org endpoints
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/org/employees")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        // 7. Edit, Deactivate, and Remove Employee safely preserving activity history
        mockMvc.perform(put("/api/org/employees/" + emp2AssocId)
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeUpdateRequest(
                                "Bob Updated", "emp2@acme.com", null,
                                "Logistics", "Lead", "EMP-02B", "Pune", "India"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bob Updated"));

        // Deactivate emp2 -> login rejected
        mockMvc.perform(patch("/api/org/employees/" + emp2AssocId + "/status")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AdminStatusRequest(false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("emp2@acme.com", emp2TempPassword))))
                .andExpect(status().isForbidden());

        // Remove emp1 from Org A -> detaches org association without deleting historical activity_logs
        long activitiesBeforeRemove = activityLogRepository.countByUserId(emp1UserId);
        assertThat(activitiesBeforeRemove).isEqualTo(2);

        mockMvc.perform(delete("/api/org/employees/" + emp1AssocId)
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isNoContent());

        assertThat(activityLogRepository.countByUserId(emp1UserId)).isEqualTo(2);
        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").doesNotExist());
    }

    @Test
    @DisplayName("Organization Forgot Password OTP flow works end-to-end")
    void organizationForgotPasswordFlow() throws Exception {
        registerTestOrg("Reset Corp", "reset@acme.com", "OldOrgPass123!", 201, true);

        mockMvc.perform(post("/api/org/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest("reset@acme.com"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtp(eq("reset@acme.com"), otpCaptor.capture(), anyInt());
        String otp = otpCaptor.getValue();

        MvcResult verifyRes = mockMvc.perform(post("/api/org/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new VerifyOtpRequest("reset@acme.com", otp))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();
        String resetToken = objectMapper.readTree(verifyRes.getResponse().getContentAsString()).get("resetToken").asText();

        mockMvc.perform(post("/api/org/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(
                                "reset@acme.com", resetToken, "NewOrgPass123!", "NewOrgPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        loginOrg("reset@acme.com", "NewOrgPass123!");
    }

    @Test
    @DisplayName("Public organization auth allows requests with no token or stale tokens while protected org APIs reject unauthenticated requests")
    void publicOrgAuthAllowsStaleTokensWhileProtectedEndpointsRequireAuth() throws Exception {
        // 1. Organization Registration without token -> 201 Created
        registerTestOrg("No Token Corp", "notoken@acme.com", "OrgPass123!", 201, false);

        // 2. Organization Registration with malformed / stale Bearer token -> still 201 Created
        byte[] pdfBytes = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        OrganizationVerificationRegisterRequest stalePayload = new OrganizationVerificationRegisterRequest(
                "Stale Token Corp", "Stale Token Corp Ltd", "Private Limited", "Clean Technology", null, null, null,
                "51–200 employees", "Contact Person", "Manager", "staletoken@acme.com", "+91 9876543210", null,
                "India", "Tamil Nadu", "Chennai", "600001", "100 Green Way", "OrgPass123!", "OrgPass123!", true, "en"
        );
        mockMvc.perform(multipart("/api/org/auth/register")
                        .file(new MockMultipartFile("application", "app.json", MediaType.APPLICATION_JSON_VALUE,
                                objectMapper.writeValueAsBytes(stalePayload)))
                        .file(new MockMultipartFile("registrationCertificate", "cert.pdf", "application/pdf", pdfBytes))
                        .file(new MockMultipartFile("addressProof", "addr.pdf", "application/pdf", pdfBytes))
                        .header("Authorization", "Bearer invalid.stale.jwt.token"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("staletoken@acme.com"));

        Organization staleOrg = organizationRepository.findByEmailIgnoreCase("staletoken@acme.com").orElseThrow();
        staleOrg.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        organizationRepository.save(staleOrg);

        // 3. Organization Login with stale Bearer token -> still 200 OK
        mockMvc.perform(post("/api/org/auth/login")
                        .header("Authorization", "Bearer invalid.stale.jwt.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OrganizationLoginRequest("staletoken@acme.com", "OrgPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 4. Protected Organization endpoints without token or with stale token -> 401 Unauthorized
        mockMvc.perform(get("/api/org/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/org/profile")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/org/employees")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/org/analytics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/org/profile")
                        .header("Authorization", "Bearer invalid.stale.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Organization Profile, Logo Upload, Settings, Security Isolation, and Safe Deactivation")
    void organizationProfileLogoAndSettingsLifecycle() throws Exception {
        // Register Org A and Org B
        registerTestOrg("Green Pulse Ltd", "profile-a@acme.com", "OrgPass123!", 201, true);
        registerTestOrg("Blue Horizon Inc", "profile-b@globex.com", "OrgPass123!", 201, true);

        String orgAToken = loginOrg("profile-a@acme.com", "OrgPass123!");
        String orgBToken = loginOrg("profile-b@globex.com", "OrgPass123!");

        // Create 1 employee for Org A so total & active employee counts show on profile
        mockMvc.perform(post("/api/org/employees")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationEmployeeCreateRequest(
                                "Emp Three", "emp1@acme.com", "EmpPass123!",
                                "Operations", "Analyst", "EMP-10", "Chennai", "India"))))
                .andExpect(status().isCreated());

        // 1. View Profile & Update Profile
        mockMvc.perform(get("/api/org/profile")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").value("Green Pulse Ltd"))
                .andExpect(jsonPath("$.employeeCount").value(1))
                .andExpect(jsonPath("$.activeEmployeeCount").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(put("/api/org/profile")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationProfileUpdateRequest(
                                "Green Pulse Global",
                                "contact@greenpulse.io",
                                "+91 44 1234 5678",
                                "https://greenpulse.io",
                                "Chennai, India",
                                "CleanTech"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").value("Green Pulse Global"))
                .andExpect(jsonPath("$.contactEmail").value("contact@greenpulse.io"))
                .andExpect(jsonPath("$.industry").value("CleanTech"));

        // Verify persistence after fresh login
        String orgAFreshToken = loginOrg("profile-a@acme.com", "OrgPass123!");
        mockMvc.perform(get("/api/org/profile")
                        .header("Authorization", "Bearer " + orgAFreshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").value("Green Pulse Global"))
                .andExpect(jsonPath("$.contactPhone").value("+91 44 1234 5678"));

        // 2. Upload Logo (reject invalid file type, accept valid PNG, verify isolation for Org B, delete)
        MockMultipartFile invalidFile = new MockMultipartFile(
                "file", "bad.txt", "text/plain", "not-an-image".getBytes());
        mockMvc.perform(multipart("/api/org/profile/logo")
                        .file(invalidFile)
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isBadRequest());

        byte[] minimalPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        MockMultipartFile validPng = new MockMultipartFile(
                "file", "logo.png", "image/png", minimalPng);
        mockMvc.perform(multipart("/api/org/profile/logo")
                        .file(validPng)
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(true))
                .andExpect(jsonPath("$.logoUrl").isNotEmpty());

        mockMvc.perform(get("/api/org/profile/logo")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(minimalPng));

        // Org B has no logo and cannot retrieve Org A's profile or logo
        mockMvc.perform(get("/api/org/profile")
                        .header("Authorization", "Bearer " + orgBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.organizationName").value("Blue Horizon Inc"))
                .andExpect(jsonPath("$.hasLogo").value(false));

        mockMvc.perform(get("/api/org/profile/logo")
                        .header("Authorization", "Bearer " + orgBToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/org/profile/logo")
                        .header("Authorization", "Bearer " + orgAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasLogo").value(false));

        // 3. Notification Preferences Persistence
        mockMvc.perform(put("/api/org/settings/notifications")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OrganizationNotificationPreferencesRequest(false, true, false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifyEmployeeActivity").value(false))
                .andExpect(jsonPath("$.notifyAnalyticsUpdates").value(true))
                .andExpect(jsonPath("$.notifyAccountAlerts").value(false));

        // 4. Settings: Change Password validation and success
        mockMvc.perform(put("/api/org/settings/password")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest("WrongPass!", "NewOrgPass99!", "NewOrgPass99!"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/org/settings/password")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest("OrgPass123!", "NewOrgPass99!", "Mismatch99!"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/org/settings/password")
                        .header("Authorization", "Bearer " + orgAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeRequest("OrgPass123!", "NewOrgPass99!", "NewOrgPass99!"))))
                .andExpect(status().isNoContent());

        // Old password fails; new password succeeds
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OrganizationLoginRequest("profile-a@acme.com", "OrgPass123!"))))
                .andExpect(status().isUnauthorized());

        String orgAPostPassToken = loginOrg("profile-a@acme.com", "NewOrgPass99!");

        // 5. Safe Account Deactivation preserves organization & employees while blocking login & JWT access
        mockMvc.perform(post("/api/org/settings/deactivate")
                        .header("Authorization", "Bearer " + orgAPostPassToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OrganizationDeactivateRequest("NewOrgPass99!"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OrganizationLoginRequest("profile-a@acme.com", "NewOrgPass99!"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/org/profile")
                        .header("Authorization", "Bearer " + orgAPostPassToken))
                .andExpect(status().isUnauthorized());

        assertThat(organizationRepository.findByEmailIgnoreCase("profile-a@acme.com")).isPresent();
        assertThat(organizationEmployeeRepository.countByOrganizationId(
                organizationRepository.findByEmailIgnoreCase("profile-a@acme.com").orElseThrow().getId()))
                .isEqualTo(1);
    }
}
