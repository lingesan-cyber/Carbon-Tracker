package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.OrganizationLoginRequest;
import com.carbon.carbondet.dto.OrganizationRegisterRequest;
import com.carbon.carbondet.dto.OrganizationResponse;
import com.carbon.carbondet.dto.OrganizationVerificationRegisterRequest;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationDocument;
import com.carbon.carbondet.entity.OrganizationVerificationHistory;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.enums.OrganizationDocumentType;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.event.OrganizationFirstLoginEvent;
import com.carbon.carbondet.event.OrganizationVerificationSubmittedEvent;
import com.carbon.carbondet.repository.OrganizationDocumentRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.OrganizationVerificationHistoryRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrganizationAuthService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationAuthService.class);

    private final OrganizationRepository organizationRepository;
    private final OrganizationEmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final OrganizationAuditService auditService;
    private final ApplicationEventPublisher eventPublisher;
    private NotificationService notificationService;
    private OrganizationDocumentRepository documentRepository;
    private OrganizationVerificationHistoryRepository verificationHistoryRepository;
    private OrganizationDocumentStorageService documentStorageService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setVerificationDependencies(
            OrganizationDocumentRepository documentRepository,
            OrganizationVerificationHistoryRepository verificationHistoryRepository,
            OrganizationDocumentStorageService documentStorageService) {
        this.documentRepository = documentRepository;
        this.verificationHistoryRepository = verificationHistoryRepository;
        this.documentStorageService = documentStorageService;
    }

    public OrganizationAuthService(
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this(organizationRepository, employeeRepository, userRepository, passwordEncoder, jwtService, null, null);
    }

    public OrganizationAuthService(
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            OrganizationAuditService auditService) {
        this(organizationRepository, employeeRepository, userRepository, passwordEncoder, jwtService, auditService, null);
    }

    @Autowired
    public OrganizationAuthService(
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Autowired(required = false) OrganizationAuditService auditService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public OrganizationResponse register(OrganizationRegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        if (organizationRepository.existsByEmailIgnoreCase(normalizedEmail)
                || userRepository.existsByEmail(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        Organization org = new Organization();
        org.setOrganizationName(request.organizationName().trim());
        org.setEmail(normalizedEmail);
        org.setPasswordHash(passwordEncoder.encode(request.password()));
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setVerificationStatus(OrganizationVerificationStatus.PENDING);
        org.setSubmittedAt(OffsetDateTime.now());
        org.setLegalOrganizationName(request.organizationName().trim());
        org.setWelcomeEmailEligible(true);

        Organization saved = organizationRepository.save(org);
        if (auditService != null) {
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.ORGANIZATION_CREATED,
                    saved.getEmail(),
                    "Organization account registered: " + saved.getOrganizationName()
            );
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_REGISTERED",
                    "ORGANIZATIONS",
                    AdminEmailNotificationEvent.Severity.INFO,
                    "admin_email_org_reg_" + saved.getId(),
                    "New Organization Registered — Carbon Tracker",
                    "New Organization Account Registered",
                    saved.getOrganizationName() + " registered a new organization account and is awaiting review.",
                    Map.of(
                            "Organization Name", saved.getOrganizationName(),
                            "Organization Email", saved.getEmail(),
                            "Verification Status", saved.getVerificationStatus() != null ? saved.getVerificationStatus().name() : "PENDING",
                            "Account Status", saved.getStatus() != null ? saved.getStatus().name() : "ACTIVE"
                    ),
                    "Review Organization Verification",
                    "/admin/organization-verification/" + saved.getId(),
                    "Sign in to the Admin Portal to review and verify this organization.",
                    OffsetDateTime.now()
            ));
        }
        return toResponse(saved, 0L);
    }

    @Transactional
    public OrganizationResponse registerWithVerification(
            OrganizationVerificationRegisterRequest request,
            MultipartFile registrationCertificate,
            MultipartFile taxDocument,
            MultipartFile addressProof,
            List<MultipartFile> supportingDocuments) {
        if (!request.password().equals(request.confirmPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords do not match");
        }
        if (!request.consentAccepted()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "You must accept the verification consent before submitting");
        }
        if (registrationCertificate == null || registrationCertificate.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Certificate of Incorporation / Organization Registration Certificate is required");
        }
        if (addressProof == null || addressProof.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Organization Address Proof is required");
        }

        String normalizedEmail = request.email().trim().toLowerCase();
        if (organizationRepository.existsByEmailIgnoreCase(normalizedEmail)
                || userRepository.existsByEmail(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        OffsetDateTime now = OffsetDateTime.now();
        Organization org = new Organization();
        org.setOrganizationName(request.organizationName().trim());
        org.setLegalOrganizationName(request.legalOrganizationName().trim());
        org.setOrganizationType(request.organizationType().trim());
        org.setIndustry(request.industry().trim());
        org.setRegistrationNumber(trimToNull(request.registrationNumber()));
        org.setTaxId(trimToNull(request.taxId()));
        org.setWebsite(trimToNull(request.website()));
        org.setOrganizationSize(request.organizationSize().trim());
        org.setContactPersonName(request.contactPersonName().trim());
        org.setContactPersonDesignation(request.contactPersonDesignation().trim());
        org.setEmail(normalizedEmail);
        org.setContactEmail(normalizedEmail);
        org.setContactPhone(request.contactPhone().trim());
        org.setAlternateContactPhone(trimToNull(request.alternateContactPhone()));
        org.setCountry(request.country().trim());
        org.setStateProvince(request.stateProvince().trim());
        org.setCity(request.city().trim());
        org.setPostalCode(request.postalCode().trim());
        org.setAddress(request.address().trim());
        org.setPasswordHash(passwordEncoder.encode(request.password()));
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setVerificationStatus(OrganizationVerificationStatus.PENDING);
        org.setSubmittedAt(now);
        org.setConsentAccepted(true);
        org.setConsentAcceptedAt(now);
        org.setPreferredLanguage(EmailTemplateLocalization.normalizeLanguage(request.preferredLanguage()));
        org.setWelcomeEmailEligible(true);

        Organization saved = organizationRepository.saveAndFlush(org);

        if (documentStorageService == null || documentRepository == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Document storage service is not configured");
        }

        List<OrganizationDocument> documentsToSave = new ArrayList<>();
        documentsToSave.add(storeDocumentRecord(saved, OrganizationDocumentType.REGISTRATION_CERTIFICATE, registrationCertificate));
        if (taxDocument != null && !taxDocument.isEmpty()) {
            documentsToSave.add(storeDocumentRecord(saved, OrganizationDocumentType.TAX_DOCUMENT, taxDocument));
        }
        documentsToSave.add(storeDocumentRecord(saved, OrganizationDocumentType.ADDRESS_PROOF, addressProof));
        if (supportingDocuments != null) {
            for (MultipartFile supporting : supportingDocuments) {
                if (supporting != null && !supporting.isEmpty()) {
                    documentsToSave.add(storeDocumentRecord(saved, OrganizationDocumentType.SUPPORTING_DOCUMENT, supporting));
                }
            }
        }
        documentRepository.saveAll(documentsToSave);

        if (verificationHistoryRepository != null) {
            OrganizationVerificationHistory history = new OrganizationVerificationHistory();
            history.setOrganization(saved);
            history.setPreviousStatus(null);
            history.setNewStatus(OrganizationVerificationStatus.PENDING);
            history.setActorEmail(saved.getEmail());
            history.setNotes("Organization registration application submitted with " + documentsToSave.size() + " document(s).");
            verificationHistoryRepository.save(history);
        }

        if (auditService != null) {
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.VERIFICATION_SUBMITTED,
                    saved.getEmail(),
                    "Organization verification application submitted: " + saved.getOrganizationName()
                            + " (" + documentsToSave.size() + " document(s))"
            );
        }

        if (notificationService != null) {
            notificationService.notifyAdmins(
                    "ORGANIZATIONS",
                    "ADMIN_ORG_VERIFICATION_REQUEST",
                    "New Organization Verification Request",
                    saved.getOrganizationName() + " (" + saved.getEmail() + ") submitted an application for verification.",
                    "notificationsModule.events.adminOrgRegistered",
                    Map.of("organizationName", saved.getOrganizationName(), "email", saved.getEmail()),
                    "ORGANIZATION",
                    saved.getId(),
                    "/admin/organization-verification/" + saved.getId(),
                    "admin_org_verify_" + saved.getId()
            );
        }

        if (eventPublisher != null) {
            log.info("Publishing OrganizationVerificationSubmittedEvent (orgId={}, notificationType=ADMIN_ORG_VERIFICATION_REQUEST)",
                    saved.getId());
            eventPublisher.publishEvent(new OrganizationVerificationSubmittedEvent(saved.getId()));
        } else {
            log.warn("ApplicationEventPublisher is null; skipping OrganizationVerificationSubmittedEvent for orgId={}",
                    saved.getId());
        }

        return toResponse(saved, 0L);
    }

    private OrganizationDocument storeDocumentRecord(
            Organization organization,
            OrganizationDocumentType documentType,
            MultipartFile file) {
        OrganizationDocumentStorageService.StoredDocumentMeta meta =
                documentStorageService.validateAndStore(organization.getId(), file);
        OrganizationDocument doc = new OrganizationDocument();
        doc.setOrganization(organization);
        doc.setDocumentType(documentType);
        doc.setOriginalFileName(meta.originalFileName());
        doc.setStorageKey(meta.storageKey());
        doc.setContentType(meta.contentType());
        doc.setFileSize(meta.fileSize());
        return doc;
    }

    private String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> login(OrganizationLoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        Organization org = organizationRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid organization email or password"));

        if (!passwordEncoder.matches(request.password(), org.getPasswordHash())) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Invalid organization email or password");
        }

        if (org.getVerificationStatus() == OrganizationVerificationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your organization registration is currently under review. You will be able to sign in once the administration team approves your application.");
        }

        if (org.getVerificationStatus() == OrganizationVerificationStatus.REJECTED) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your organization application was not approved. Please contact Carbon Tracker administration for further information.");
        }

        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "This organization account is inactive");
        }

        String token = jwtService.generateOrganizationToken(org.getEmail(), org.getId());
        long employeeCount = employeeRepository.countByOrganizationId(org.getId());
        long activeEmployeeCount = employeeRepository.countByOrganizationIdAndUserActiveTrue(org.getId());

        Map<String, Object> response = new HashMap<>();
        response.put("message", "Login successful");
        response.put("token", token);
        response.put("id", org.getId());
        response.put("name", org.getOrganizationName());
        response.put("organizationName", org.getOrganizationName());
        response.put("email", org.getEmail());
        response.put("role", "ORGANIZATION");
        response.put("accountType", "ORGANIZATION");
        response.put("status", org.getStatus().name());
        response.put("verificationStatus", org.getVerificationStatus() != null ? org.getVerificationStatus().name() : OrganizationVerificationStatus.APPROVED.name());
        response.put("employeeCount", employeeCount);
        response.put("activeEmployeeCount", activeEmployeeCount);
        response.put("contactEmail", org.getContactEmail());
        response.put("contactPhone", org.getContactPhone());
        response.put("website", org.getWebsite());
        response.put("address", org.getAddress());
        response.put("industry", org.getIndustry());
        response.put("hasLogo", hasLogo(org));
        response.put("logoUrl", buildLogoUrl(org));
        response.put("notifyEmployeeActivity", org.isNotifyEmployeeActivity());
        response.put("notifyAnalyticsUpdates", org.isNotifyAnalyticsUpdates());
        response.put("notifyAccountAlerts", org.isNotifyAccountAlerts());
        response.put("createdAt", org.getCreatedAt());
        response.put("updatedAt", org.getUpdatedAt());

        if (eventPublisher != null
                && org.getId() != null
                && org.isWelcomeEmailEligible()
                && "NONE".equals(org.getWelcomeEmailStatus())) {
            eventPublisher.publishEvent(new OrganizationFirstLoginEvent(org.getId()));
        }

        return response;
    }

    @Transactional(readOnly = true)
    public Organization getCurrentOrganization(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return organizationRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Authenticated organization not found"));
    }

    @Transactional(readOnly = true)
    public OrganizationResponse getCurrentOrganizationResponse(String email) {
        Organization org = getCurrentOrganization(email);
        return toResponse(org);
    }

    public OrganizationResponse toResponse(Organization org) {
        long employeeCount = employeeRepository.countByOrganizationId(org.getId());
        long activeEmployeeCount = employeeRepository.countByOrganizationIdAndUserActiveTrue(org.getId());
        return toResponse(org, employeeCount, activeEmployeeCount);
    }

    private OrganizationResponse toResponse(Organization org, long employeeCount) {
        long activeEmployeeCount = employeeRepository.countByOrganizationIdAndUserActiveTrue(org.getId());
        return toResponse(org, employeeCount, activeEmployeeCount);
    }

    private OrganizationResponse toResponse(Organization org, long employeeCount, long activeEmployeeCount) {
        boolean logoPresent = hasLogo(org);
        return new OrganizationResponse(
                org.getId(),
                org.getOrganizationName(),
                org.getOrganizationName(),
                org.getEmail(),
                org.getStatus().name(),
                "ORGANIZATION",
                "ORGANIZATION",
                employeeCount,
                activeEmployeeCount,
                org.getContactEmail(),
                org.getContactPhone(),
                org.getWebsite(),
                org.getAddress(),
                org.getIndustry(),
                logoPresent,
                buildLogoUrl(org),
                org.isNotifyEmployeeActivity(),
                org.isNotifyAnalyticsUpdates(),
                org.isNotifyAccountAlerts(),
                org.getVerificationStatus() != null ? org.getVerificationStatus().name() : OrganizationVerificationStatus.APPROVED.name(),
                org.getCreatedAt(),
                org.getUpdatedAt()
        );
    }

    private boolean hasLogo(Organization org) {
        return org.getLogoFileName() != null && !org.getLogoFileName().isBlank();
    }

    private String buildLogoUrl(Organization org) {
        if (!hasLogo(org)) {
            return null;
        }
        long version = org.getLogoUpdatedAt() != null
                ? org.getLogoUpdatedAt().toInstant().toEpochMilli()
                : System.currentTimeMillis();
        return "/api/org/profile/logo?v=" + version;
    }
}
