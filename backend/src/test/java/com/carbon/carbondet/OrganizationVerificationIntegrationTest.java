package com.carbon.carbondet;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationDocument;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationDocumentType;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.*;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.OrganizationVerificationEmailLocalization;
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
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "carbon.upload.org-docs-dir=target/test-org-docs",
        "carbon.upload.org-logo-dir=target/test-org-verif-logos"
})
class OrganizationVerificationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationDocumentRepository documentRepository;

    @Autowired
    private OrganizationVerificationHistoryRepository historyRepository;

    @Autowired
    private OrganizationAuditLogRepository auditLogRepository;

    @Autowired
    private OrganizationEmployeeRepository employeeRepository;

    @Autowired
    private OrganizationPasswordResetTokenRepository resetTokenRepository;

    @Autowired
    private GoalNotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private JavaMailSender mailSender;

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private User adminUser;
    private User soloUser;
    private String adminToken;
    private String soloToken;
    private final List<CapturedMail> sentEmails = new ArrayList<>();

    private record CapturedMail(List<String> from, List<String> to, String subject, String body, boolean hasAttachmentPart) {}

    private static final byte[] VALID_PDF_BYTES = "%PDF-1.4\n1 0 obj\n<< /Type /Catalog >>\nendobj\ntrailer\n<< /Root 1 0 R >>\n%%EOF\n"
            .getBytes(StandardCharsets.UTF_8);

    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private static final byte[] VALID_JPG_BYTES = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01
    };

    private static final byte[] VALID_DOC_BYTES = new byte[]{
            (byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1,
            0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
    };

    private static final byte[] VALID_DOCX_BYTES = buildMinimalDocxBytes();

    private static byte[] buildMinimalDocxBytes() {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zos.write("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"></Types>"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("word/document.xml"));
            zos.write("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"/>"
                    .getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to build test DOCX archive", ex);
        }
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();

        sentEmails.clear();
        reset(mailSender);
        when(mailSender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(inv -> {
            MimeMessage mm = inv.getArgument(0);
            mm.saveChanges();
            Address[] senders = mm.getFrom();
            List<String> fromList = senders == null ? List.of() : Arrays.stream(senders).map(Address::toString).toList();
            Address[] rcpts = mm.getAllRecipients();
            List<String> toList = rcpts == null ? List.of() : Arrays.stream(rcpts).map(Address::toString).toList();
            StringBuilder sb = new StringBuilder();
            boolean[] hasAttachment = {false};
            collectMimeParts(mm.getContent(), sb, hasAttachment);
            sentEmails.add(new CapturedMail(fromList, toList, mm.getSubject(), sb.toString(), hasAttachment[0]));
            return null;
        }).when(mailSender).send(any(MimeMessage.class));

        notificationRepository.deleteAll();
        auditLogRepository.deleteAll();
        historyRepository.deleteAll();
        documentRepository.deleteAll();
        resetTokenRepository.deleteAll();
        employeeRepository.deleteAll();
        organizationRepository.deleteAll();

        for (String email : new String[]{
                "verif-admin@carbon.local",
                "verif-solo@individual.local",
                "verif-emp@pending-org.local"
        }) {
            userRepository.findByEmail(email).ifPresent(userRepository::delete);
        }

        adminUser = new User();
        adminUser.setName("Verification Admin");
        adminUser.setEmail("verif-admin@carbon.local");
        adminUser.setPasswordHash(passwordEncoder.encode("AdminPass123!"));
        adminUser.setRole(Role.ADMIN);
        adminUser.setActive(true);
        adminUser = userRepository.save(adminUser);

        soloUser = new User();
        soloUser.setName("Solo Individual");
        soloUser.setEmail("verif-solo@individual.local");
        soloUser.setPasswordHash(passwordEncoder.encode("SoloPass123!"));
        soloUser.setRole(Role.USER);
        soloUser.setActive(true);
        soloUser = userRepository.save(soloUser);

        adminToken = jwtService.generateToken(adminUser.getEmail(), adminUser.getId());
        soloToken = jwtService.generateToken(soloUser.getEmail(), soloUser.getId());
    }

    private void collectMimeParts(Object content, StringBuilder sb, boolean[] hasAttachment) throws Exception {
        if (content == null) return;
        if (content instanceof String s) {
            sb.append(s).append("\n");
        } else if (content instanceof Multipart mp) {
            for (int i = 0; i < mp.getCount(); i++) {
                var part = mp.getBodyPart(i);
                if (jakarta.mail.Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())) {
                    hasAttachment[0] = true;
                }
                collectMimeParts(part.getContent(), sb, hasAttachment);
            }
        } else if (content instanceof jakarta.mail.Part part) {
            if (jakarta.mail.Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())) {
                hasAttachment[0] = true;
            }
            collectMimeParts(part.getContent(), sb, hasAttachment);
        }
    }

    private OrganizationVerificationRegisterRequest sampleApplication(String orgName, String email) {
        return new OrganizationVerificationRegisterRequest(
                orgName,
                orgName + " Private Limited",
                "Private Limited",
                "Clean Technology",
                "CIN-U74999TN2026PTC001",
                "33ABCDE1234F1Z5",
                "https://greenpulse.example.com",
                "51–200 employees",
                "Priya Nair",
                "Head of Sustainability",
                email,
                "+91 98765 43210",
                "+91 44 2222 1111",
                "India",
                "Tamil Nadu",
                "Chennai",
                "600001",
                "Plot 42, Guindy Industrial Estate",
                "OrgPass123!",
                "OrgPass123!",
                true,
                "en"
        );
    }

    private MockMultipartHttpServletRequestBuilder buildRegistrationRequest(
            OrganizationVerificationRegisterRequest payload,
            MockMultipartFile regCert,
            MockMultipartFile taxDoc,
            MockMultipartFile addressProof,
            MockMultipartFile... supportingDocs) throws Exception {
        MockMultipartFile appPart = new MockMultipartFile(
                "application",
                "application.json",
                MediaType.APPLICATION_JSON_VALUE,
                objectMapper.writeValueAsBytes(payload)
        );
        MockMultipartHttpServletRequestBuilder builder = multipart("/api/org/auth/register").file(appPart);
        if (regCert != null) builder.file(regCert);
        if (taxDoc != null) builder.file(taxDoc);
        if (addressProof != null) builder.file(addressProof);
        for (MockMultipartFile sup : supportingDocs) {
            if (sup != null) builder.file(sup);
        }
        return builder;
    }

    private MockMultipartFile validCertFile() {
        return new MockMultipartFile("registrationCertificate", "incorporation.pdf", "application/pdf", VALID_PDF_BYTES);
    }

    private MockMultipartFile validTaxFile() {
        return new MockMultipartFile("taxDocument", "gst.png", "image/png", VALID_PNG_BYTES);
    }

    private MockMultipartFile validAddressFile() {
        return new MockMultipartFile("addressProof", "address.jpg", "image/jpeg", VALID_JPG_BYTES);
    }

    private MockMultipartFile validSupportingFile(String name) {
        return new MockMultipartFile("supportingDocuments", name, "application/pdf", VALID_PDF_BYTES);
    }

    @Test
    @DisplayName("1, 5, 6, 12, 14, 15, 16: Full registration -> PENDING blocked -> Admin review/preview/download/approve -> email & login allowed")
    void endToEndRegistrationVerificationAndApprovalWorkflow() throws Exception {
        String orgEmail = "greenpulse@org.local";
        OrganizationVerificationRegisterRequest req = sampleApplication("GreenPulse Energy", orgEmail);

        // 1. Register with required + optional + multiple supporting documents
        MvcResult regRes = mockMvc.perform(buildRegistrationRequest(
                        req,
                        validCertFile(),
                        validTaxFile(),
                        validAddressFile(),
                        validSupportingFile("board-resolution.pdf"),
                        validSupportingFile("esg-charter.pdf")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationName").value("GreenPulse Energy"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andReturn();

        Long orgId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("id").asLong();

        // Admin email notification dispatched after commit with required details and NO attachments
        assertThat(sentEmails).isNotEmpty();
        CapturedMail adminAlert = sentEmails.stream()
                .filter(m -> m.to().contains("verif-admin@carbon.local"))
                .findFirst()
                .orElseThrow();
        assertThat(adminAlert.from()).containsExactly("test@carbon.local");
        assertThat(adminAlert.subject()).isEqualTo("New Organization Verification Request - Carbon Tracker");
        assertThat(adminAlert.hasAttachmentPart()).isFalse();
        assertThat(adminAlert.body()).contains(
                "GreenPulse Energy",
                "GreenPulse Energy Private Limited",
                orgEmail,
                "Private Limited",
                "Clean Technology",
                "CIN-U74999TN2026PTC001",
                "33ABCDE1234F1Z5",
                "Priya Nair",
                "Head of Sustainability",
                "+91 98765 43210",
                "Chennai",
                "51–200 employees",
                "5 document(s) (Registration Certificate: 1, GST / Tax Document: 1, Address Proof: 1, Supporting Document: 2)",
                "Review Organization Application",
                "/admin/organization-verification/" + orgId
        );

        // 5. Duplicate organization email rejected (409)
        mockMvc.perform(buildRegistrationRequest(req, validCertFile(), null, validAddressFile()))
                .andExpect(status().isConflict());
        // Duplicate against existing individual email rejected (409)
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Dup Solo", soloUser.getEmail()),
                        validCertFile(), null, validAddressFile()))
                .andExpect(status().isConflict());

        // 6. PENDING organization login is blocked with exact response and no JWT
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(orgEmail, "OrgPass123!"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(
                        "Your organization registration is currently under review. You will be able to sign in once the administration team approves your application."))
                .andExpect(jsonPath("$.token").doesNotExist());

        // 12. Admin views summary and pending applications
        mockMvc.perform(get("/api/admin/organization-verifications/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").value(1))
                .andExpect(jsonPath("$.pendingApplications").value(1))
                .andExpect(jsonPath("$.approvedOrganizations").value(0))
                .andExpect(jsonPath("$.rejectedApplications").value(0));

        mockMvc.perform(get("/api/admin/organization-verifications")
                        .param("status", "PENDING")
                        .param("search", "GreenPulse")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.content[0].documentCount").value(5));

        // 14. Admin inspects details and securely previews/downloads PDF and PNG documents
        MvcResult detailRes = mockMvc.perform(get("/api/admin/organization-verifications/" + orgId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.legalOrganizationName").value("GreenPulse Energy Private Limited"))
                .andExpect(jsonPath("$.documents.length()").value(5))
                .andExpect(jsonPath("$.requiredDocumentsStatus.REGISTRATION_CERTIFICATE").value(true))
                .andExpect(jsonPath("$.requiredDocumentsStatus.TAX_DOCUMENT").value(true))
                .andExpect(jsonPath("$.requiredDocumentsStatus.ADDRESS_PROOF").value(true))
                .andExpect(jsonPath("$.requiredDocumentsStatus.SUPPORTING_DOCUMENT").value(true))
                .andExpect(jsonPath("$.verificationHistory.length()").value(1))
                .andReturn();

        JsonNode detailJson = objectMapper.readTree(detailRes.getResponse().getContentAsString());
        Long certDocId = detailJson.get("documents").get(0).get("id").asLong();

        mockMvc.perform(get("/api/admin/organization-verifications/" + orgId + "/documents/" + certDocId + "/preview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(VALID_PDF_BYTES));

        mockMvc.perform(get("/api/admin/organization-verifications/" + orgId + "/documents/" + certDocId + "/download")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(content().bytes(VALID_PDF_BYTES));

        // 15 & 16. Admin approves organization -> status updated, history & audit recorded, approval email dispatched
        sentEmails.clear();
        mockMvc.perform(post("/api/admin/organization-verifications/" + orgId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.reviewedByAdminId").value(adminUser.getId()))
                .andExpect(jsonPath("$.verificationHistory.length()").value(2));

        // Duplicate approval rejected (409)
        mockMvc.perform(post("/api/admin/organization-verifications/" + orgId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        List<CapturedMail> orgApprovalMails = sentEmails.stream()
                .filter(m -> m.to().contains(orgEmail))
                .toList();
        assertThat(orgApprovalMails).hasSize(1);
        CapturedMail approvalMail = orgApprovalMails.get(0);
        assertThat(approvalMail.to()).containsExactly(orgEmail);
        assertThat(approvalMail.subject()).isEqualTo("Your Organization Has Been Verified - Carbon Tracker");
        assertThat(approvalMail.body()).contains(
                "Congratulations!",
                "Your organization account is now approved.",
                "Sign In to Carbon Tracker",
                "/login?mode=organization"
        );
        // Any additional emails must be admin notifications only (never leaked to unrelated addresses)
        List<String> activeAdminEmails = userRepository.findByRoleAndActiveTrue(Role.ADMIN).stream()
                .map(User::getEmail).toList();
        assertThat(sentEmails.stream().filter(m -> !m.to().contains(orgEmail)).toList())
                .allSatisfy(m -> {
                    assertThat(activeAdminEmails).containsAll(m.to());
                    assertThat(m.body()).contains("Carbon Tracker Administration System", "/admin/organizations/");
                });

        // 7. Approved organization can now log in and access /api/org/auth/me
        MvcResult loginRes = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(orgEmail, "OrgPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"))
                .andReturn();
        String orgToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/org/auth/me")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(orgEmail));
    }

    @Test
    @DisplayName("2, 3, 4: Required documents, invalid file type/signature, and oversized (>5 MB) document validations")
    void documentAndFieldValidations() throws Exception {
        // 2. Missing required registrationCertificate -> 400
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Missing Cert Org", "missing-cert@org.local"),
                        null, null, validAddressFile()))
                .andExpect(status().isBadRequest());

        // 2. Missing required addressProof -> 400
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Missing Addr Org", "missing-addr@org.local"),
                        validCertFile(), null, null))
                .andExpect(status().isBadRequest());

        // 3. Invalid extension / MIME type -> 400
        MockMultipartFile badType = new MockMultipartFile(
                "registrationCertificate", "script.exe", "application/octet-stream", "MZ_EXE".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Bad Ext Org", "bad-ext@org.local"),
                        badType, null, validAddressFile()))
                .andExpect(status().isBadRequest());

        // 3. Spoofed PDF extension/MIME with non-PDF magic bytes -> 400
        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "registrationCertificate", "fake.pdf", "application/pdf", "not-actually-a-pdf".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Spoofed PDF Org", "spoofed@org.local"),
                        spoofedPdf, null, validAddressFile()))
                .andExpect(status().isBadRequest());

        // 4. Oversized (> 5 MB) file -> 400
        byte[] oversized = new byte[(5 * 1024 * 1024) + 128];
        System.arraycopy(VALID_PDF_BYTES, 0, oversized, 0, VALID_PDF_BYTES.length);
        MockMultipartFile oversizedPdf = new MockMultipartFile(
                "registrationCertificate", "huge.pdf", "application/pdf", oversized);
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Oversized Org", "oversized@org.local"),
                        oversizedPdf, null, validAddressFile()))
                .andExpect(status().isBadRequest());

        assertThat(organizationRepository.count()).isZero();
    }

    @Test
    @DisplayName("8, 17, 18: Rejection requires reason, blocks login, preserves org/docs, and dispatches rejection email with reason")
    void rejectionWorkflowAndLoginBlock() throws Exception {
        String orgEmail = "rejected-org@org.local";
        MvcResult regRes = mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Rejected Solar", orgEmail),
                        validCertFile(), null, validAddressFile()))
                .andExpect(status().isCreated())
                .andReturn();
        Long orgId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("id").asLong();

        // 17. Blank rejection reason rejected (400)
        mockMvc.perform(post("/api/admin/organization-verifications/" + orgId + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationRejectionRequest("   "))))
                .andExpect(status().isBadRequest());

        // 18. Valid rejection
        sentEmails.clear();
        String reason = "Certificate of incorporation scan is illegible. Please contact support.";
        mockMvc.perform(post("/api/admin/organization-verifications/" + orgId + "/reject")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationRejectionRequest(reason))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value(reason))
                .andExpect(jsonPath("$.documents.length()").value(2));

        // Organization & documents preserved in PostgreSQL
        Organization persisted = organizationRepository.findById(orgId).orElseThrow();
        assertThat(persisted.getVerificationStatus()).isEqualTo(OrganizationVerificationStatus.REJECTED);
        assertThat(documentRepository.countByOrganizationId(orgId)).isEqualTo(2);

        // Rejection email contains reason (addressed solely to the organization); additional emails are admin alerts only
        List<CapturedMail> orgRejectionMails = sentEmails.stream()
                .filter(m -> m.to().contains(orgEmail))
                .toList();
        assertThat(orgRejectionMails).hasSize(1);
        assertThat(orgRejectionMails.get(0).to()).containsExactly(orgEmail);
        assertThat(orgRejectionMails.get(0).body()).contains(reason);
        List<String> activeAdminEmails = userRepository.findByRoleAndActiveTrue(Role.ADMIN).stream()
                .map(User::getEmail).toList();
        assertThat(sentEmails.stream().filter(m -> !m.to().contains(orgEmail)).toList())
                .allSatisfy(m -> {
                    assertThat(activeAdminEmails).containsAll(m.to());
                    assertThat(m.body()).contains("Carbon Tracker Administration System", "/admin/organization-verification/");
                });

        // 8. REJECTED organization login blocked with exact message and no JWT
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest(orgEmail, "OrgPass123!"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(
                        "Your organization application was not approved. Please contact Carbon Tracker administration for further information."))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("9, 10, 11, 13, 20: Existing approved orgs, standalone individuals, employee gating, security isolation, and deactivation")
    void securityIsolationExistingOrgsEmployeesAndDeactivation() throws Exception {
        // 9. Existing pre-approved organization continues working
        Organization existingApproved = new Organization();
        existingApproved.setOrganizationName("Legacy Verified Org");
        existingApproved.setLegalOrganizationName("Legacy Verified Org Pvt Ltd");
        existingApproved.setEmail("legacy@org.local");
        existingApproved.setPasswordHash(passwordEncoder.encode("LegacyPass123!"));
        existingApproved.setStatus(OrganizationStatus.ACTIVE);
        existingApproved.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        existingApproved.setSubmittedAt(OffsetDateTime.now().minusDays(30));
        existingApproved = organizationRepository.save(existingApproved);

        MvcResult legacyLogin = mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("legacy@org.local", "LegacyPass123!"))))
                .andExpect(status().isOk())
                .andReturn();
        String legacyToken = objectMapper.readTree(legacyLogin.getResponse().getContentAsString()).get("token").asText();

        // 10. Standalone individual user login unaffected
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(soloUser.getEmail(), "SoloPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 11. Employee linked to PENDING organization cannot log in or use existing token
        MvcResult pendingRes = mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Pending Parent Org", "pending-parent@org.local"),
                        validCertFile(), null, validAddressFile()))
                .andExpect(status().isCreated())
                .andReturn();
        Long pendingOrgId = objectMapper.readTree(pendingRes.getResponse().getContentAsString()).get("id").asLong();
        Organization pendingOrg = organizationRepository.findById(pendingOrgId).orElseThrow();

        User empUser = new User();
        empUser.setName("Pending Org Employee");
        empUser.setEmail("verif-emp@pending-org.local");
        empUser.setPasswordHash(passwordEncoder.encode("EmpPass123!"));
        empUser.setRole(Role.USER);
        empUser.setActive(true);
        empUser = userRepository.save(empUser);

        OrganizationEmployee assoc = new OrganizationEmployee();
        assoc.setOrganization(pendingOrg);
        assoc.setUser(empUser);
        employeeRepository.save(assoc);

        String empToken = jwtService.generateToken(empUser.getEmail(), empUser.getId());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(empUser.getEmail(), "EmpPass123!"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/profile")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isUnauthorized());

        // Once admin approves parent org, employee can log in
        mockMvc.perform(post("/api/admin/organization-verifications/" + pendingOrgId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(empUser.getEmail(), "EmpPass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // 13. Non-admin cannot access verification endpoints
        mockMvc.perform(get("/api/admin/organization-verifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/organization-verifications").header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/organization-verifications").header("Authorization", "Bearer " + legacyToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/organization-verifications/" + pendingOrgId + "/approve")
                        .header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/organization-verifications/" + pendingOrgId + "/reject")
                        .header("Authorization", "Bearer " + legacyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"unauthorized\"}"))
                .andExpect(status().isForbidden());

        // Cross-org document access blocked (404)
        OrganizationDocument doc = documentRepository.findAllByOrganizationIdOrderByUploadedAtAscIdAsc(pendingOrgId).get(0);
        mockMvc.perform(get("/api/admin/organization-verifications/" + existingApproved.getId()
                        + "/documents/" + doc.getId() + "/download")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // 20. Existing deactivation / reactivation behavior remains intact
        mockMvc.perform(put("/api/admin/organizations/" + existingApproved.getId() + "/deactivate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("legacy@org.local", "LegacyPass123!"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/admin/organizations/" + existingApproved.getId() + "/activate")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mockMvc.perform(post("/api/org/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OrganizationLoginRequest("legacy@org.local", "LegacyPass123!"))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("19 & 12-language localization: SMTP failure does not roll back registration or approval, and all 12 email languages render")
    void emailFailureDoesNotRollbackAndTwelveLanguagesSupported() throws Exception {
        doThrow(new MailSendException("SMTP unavailable")).when(mailSender).send(any(MimeMessage.class));

        String orgEmail = "resilient-org@org.local";
        MvcResult regRes = mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Resilient Org", orgEmail),
                        validCertFile(), null, validAddressFile()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andReturn();
        Long orgId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("id").asLong();

        assertThat(organizationRepository.findById(orgId)).isPresent();

        mockMvc.perform(post("/api/admin/organization-verifications/" + orgId + "/approve")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"));

        assertThat(organizationRepository.findById(orgId).orElseThrow().getVerificationStatus())
                .isEqualTo(OrganizationVerificationStatus.APPROVED);

        for (String lang : List.of("en", "ta", "hi", "te", "ml", "kn", "bn", "mr", "gu", "pa", "ur", "or")) {
            var appCopy = OrganizationVerificationEmailLocalization.getApprovalCopy(lang);
            var rejCopy = OrganizationVerificationEmailLocalization.getRejectionCopy(lang);
            assertThat(appCopy.subject()).isNotBlank();
            assertThat(appCopy.ctaButton()).isNotBlank();
            assertThat(rejCopy.subject()).isNotBlank();
            assertThat(rejCopy.reasonHeading()).isNotBlank();
            if ("ur".equals(lang)) {
                assertThat(appCopy.dir()).isEqualTo("rtl");
                assertThat(rejCopy.dir()).isEqualTo("rtl");
            }
        }
    }

    @Test
    @DisplayName("Word documents (.doc and .docx) upload, canonical MIME fallback, download, and spoof rejection")
    void wordDocumentsUploadAndValidation() throws Exception {
        MockMultipartFile docxCert = new MockMultipartFile(
                "registrationCertificate",
                "incorporation.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                VALID_DOCX_BYTES
        );
        MockMultipartFile docAddress = new MockMultipartFile(
                "addressProof",
                "lease-agreement.doc",
                "application/msword",
                VALID_DOC_BYTES
        );
        MockMultipartFile fallbackMimeSupportingDocx = new MockMultipartFile(
                "supportingDocuments",
                "board-resolution.docx",
                "application/octet-stream",
                VALID_DOCX_BYTES
        );

        MvcResult regRes = mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("WordDocs Org", "worddocs@org.local"),
                        docxCert, null, docAddress, fallbackMimeSupportingDocx))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andReturn();

        Long orgId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult detailRes = mockMvc.perform(get("/api/admin/organization-verifications/" + orgId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documents.length()").value(3))
                .andReturn();

        JsonNode docs = objectMapper.readTree(detailRes.getResponse().getContentAsString()).get("documents");
        Long certDocId = docs.get(0).get("id").asLong();
        assertThat(docs.get(0).get("contentType").asText())
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(docs.get(1).get("contentType").asText()).isEqualTo("application/msword");
        assertThat(docs.get(2).get("contentType").asText())
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");

        mockMvc.perform(get("/api/admin/organization-verifications/" + orgId + "/documents/" + certDocId + "/download")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .andExpect(content().bytes(VALID_DOCX_BYTES));

        // Spoofed .docx containing plain text instead of OOXML ZIP must be rejected (400)
        MockMultipartFile spoofedDocx = new MockMultipartFile(
                "registrationCertificate",
                "spoofed.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "not-a-word-doc".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Spoofed DOCX Org", "spoofed-docx@org.local"),
                        spoofedDocx, null, docAddress))
                .andExpect(status().isBadRequest());

        // Spoofed .doc containing plain text instead of OLE2/RTF must be rejected (400)
        MockMultipartFile spoofedDoc = new MockMultipartFile(
                "registrationCertificate",
                "spoofed.doc",
                "application/msword",
                "not-a-legacy-doc".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(buildRegistrationRequest(
                        sampleApplication("Spoofed DOC Org", "spoofed-doc@org.local"),
                        spoofedDoc, null, docAddress))
                .andExpect(status().isBadRequest());
    }

    @Autowired
    private com.carbon.carbondet.listener.OrganizationVerificationEmailListener verificationEmailListener;

    @Test
    @DisplayName("Async listener dispatch & Tamil localization deliver admin and approval emails via ThreadPoolTaskExecutor")
    void asyncListenerAndLocalizedApprovalEmail() throws Exception {
        Object previousAsync = ReflectionTestUtils.getField(verificationEmailListener, "asyncEnabled");
        ReflectionTestUtils.setField(verificationEmailListener, "asyncEnabled", true);
        try {
            int expectedAdminCount = userRepository.findByRoleAndActiveTrue(Role.ADMIN).size();
            // Expect: verification request emails (expectedAdminCount) + approval email (1) + admin approval alert emails (expectedAdminCount)
            var countdown = new java.util.concurrent.CountDownLatch((expectedAdminCount * 2) + 1);
            List<CapturedMail> asyncCaptured = Collections.synchronizedList(new ArrayList<>());
            doAnswer(inv -> {
                MimeMessage mm = inv.getArgument(0);
                mm.saveChanges();
                Address[] rcpts = mm.getAllRecipients();
                List<String> toList = rcpts == null ? List.of() : Arrays.stream(rcpts).map(Address::toString).toList();
                StringBuilder sb = new StringBuilder();
                boolean[] hasAttachment = {false};
                collectMimeParts(mm.getContent(), sb, hasAttachment);
                asyncCaptured.add(new CapturedMail(
                        mm.getFrom() == null ? List.of() : Arrays.stream(mm.getFrom()).map(Address::toString).toList(),
                        toList, mm.getSubject(), sb.toString(), hasAttachment[0]));
                countdown.countDown();
                return null;
            }).when(mailSender).send(any(MimeMessage.class));

            OrganizationVerificationRegisterRequest tamilReq = new OrganizationVerificationRegisterRequest(
                    "Tamil Solar",
                    "Tamil Solar Private Limited",
                    "Private Limited",
                    "Renewable Energy",
                    "CIN-TN-2026",
                    "33TN2026F1Z5",
                    "https://tamilsolar.org",
                    "11–50 employees",
                    "Karthik",
                    "Founder",
                    "tamil-org@org.local",
                    "+91 94440 12345",
                    null,
                    "India",
                    "Tamil Nadu",
                    "Coimbatore",
                    "641001",
                    "10 Race Course Road",
                    "OrgPass123!",
                    "OrgPass123!",
                    true,
                    "ta"
            );

            MvcResult regRes = mockMvc.perform(buildRegistrationRequest(
                            tamilReq, validCertFile(), null, validAddressFile()))
                    .andExpect(status().isCreated())
                    .andReturn();
            Long orgId = objectMapper.readTree(regRes.getResponse().getContentAsString()).get("id").asLong();

            mockMvc.perform(post("/api/admin/organization-verifications/" + orgId + "/approve")
                            .header("Authorization", "Bearer " + adminToken))
                    .andExpect(status().isOk());

            boolean completed = countdown.await(5, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(completed).isTrue();
            assertThat(asyncCaptured).hasSize((expectedAdminCount * 2) + 1);
            assertThat(asyncCaptured).anySatisfy(m -> {
                assertThat(m.to()).containsExactly("verif-admin@carbon.local");
                assertThat(m.body()).contains("Tamil Solar", "Tamil Solar Private Limited", "Review Organization Application");
            });
            var tamilCopy = OrganizationVerificationEmailLocalization.getApprovalCopy("ta");
            assertThat(asyncCaptured.stream().filter(m -> m.to().contains("tamil-org@org.local")).toList())
                    .hasSize(1)
                    .allSatisfy(m -> {
                        assertThat(m.to()).containsExactly("tamil-org@org.local");
                        assertThat(m.subject()).isEqualTo(tamilCopy.subject());
                        assertThat(m.body()).contains(tamilCopy.ctaButton(), "/login?mode=organization");
                    });
        } finally {
            ReflectionTestUtils.setField(verificationEmailListener, "asyncEnabled", previousAsync);
        }
    }
}
