package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.OrganizationDeactivateRequest;
import com.carbon.carbondet.dto.OrganizationNotificationPreferencesRequest;
import com.carbon.carbondet.dto.OrganizationProfileUpdateRequest;
import com.carbon.carbondet.dto.OrganizationResponse;
import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.repository.OrganizationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class OrganizationProfileService {

    private static final long MAX_LOGO_SIZE_BYTES = 2L * 1024 * 1024; // 2 MB
    private static final Map<String, String> ALLOWED_MIME_TO_EXT = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/webp", "webp"
    );

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final OrganizationAuditService auditService;
    private final Path logoStorageRoot;
    private NotificationService notificationService;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    public record LogoContent(byte[] data, MediaType mediaType, String fileName) {}

    public OrganizationProfileService(
            OrganizationAuthService organizationAuthService,
            OrganizationRepository organizationRepository,
            PasswordEncoder passwordEncoder,
            @Value("${carbon.upload.org-logo-dir:uploads/org-logos}") String logoStorageDir) {
        this(organizationAuthService, organizationRepository, passwordEncoder, null, logoStorageDir);
    }

    @Autowired
    public OrganizationProfileService(
            OrganizationAuthService organizationAuthService,
            OrganizationRepository organizationRepository,
            PasswordEncoder passwordEncoder,
            @Autowired(required = false) OrganizationAuditService auditService,
            @Value("${carbon.upload.org-logo-dir:uploads/org-logos}") String logoStorageDir) {
        this.organizationAuthService = organizationAuthService;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.logoStorageRoot = Paths.get(logoStorageDir).toAbsolutePath().normalize();
    }

    @Transactional
    public OrganizationResponse updateProfile(String orgEmail, OrganizationProfileUpdateRequest request) {
        Organization org = requireActiveOrganization(orgEmail);
        Organization saved = applyProfileUpdate(org, request);
        if (auditService != null) {
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.PROFILE_UPDATED,
                    orgEmail,
                    "Organization profile updated by organization administrator: " + saved.getOrganizationName()
            );
        }
        if (notificationService != null && saved.isNotifyAccountAlerts()) {
            notificationService.notifyOrganization(
                    saved,
                    "ORGANIZATION",
                    "ORG_PROFILE_UPDATED",
                    "Organization Profile Updated",
                    "Your organization profile for \"" + saved.getOrganizationName() + "\" was updated.",
                    "notificationsModule.events.orgProfileUpdated",
                    Map.of("organizationName", saved.getOrganizationName()),
                    "ORGANIZATION",
                    saved.getId(),
                    "/org/profile",
                    "org_profile_" + saved.getId() + "_" + System.currentTimeMillis()
            );
        }
        return organizationAuthService.toResponse(saved);
    }

    @Transactional
    public Organization applyProfileUpdate(Organization org, OrganizationProfileUpdateRequest request) {
        org.setOrganizationName(request.organizationName().trim());
        org.setContactEmail(trimToNull(request.contactEmail()));
        org.setContactPhone(trimToNull(request.contactPhone()));
        org.setWebsite(trimToNull(request.website()));
        org.setAddress(trimToNull(request.address()));
        org.setIndustry(trimToNull(request.industry()));
        return organizationRepository.saveAndFlush(org);
    }

    @Transactional
    public OrganizationResponse uploadLogo(String orgEmail, MultipartFile file) {
        Organization org = requireActiveOrganization(orgEmail);
        Organization saved = applyLogoUpload(org, file);
        if (auditService != null) {
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.LOGO_UPDATED,
                    orgEmail,
                    "Organization logo updated"
            );
        }
        return organizationAuthService.toResponse(saved);
    }

    @Transactional
    public Organization applyLogoUpload(Organization org, MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please select an image file to upload");
        }
        if (file.getSize() > MAX_LOGO_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Logo file size must not exceed 2 MB");
        }

        String rawContentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        String extension = ALLOWED_MIME_TO_EXT.get(rawContentType);
        if (extension == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unsupported image format. Allowed formats: PNG, JPG, JPEG, WebP");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read uploaded logo file");
        }

        if (!hasValidImageSignature(bytes, extension)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Uploaded file content does not match PNG, JPG, JPEG, or WebP format");
        }

        String previousFileName = org.getLogoFileName();
        String storedFileName = "org-" + org.getId() + "-" + UUID.randomUUID() + "." + extension;

        try {
            Files.createDirectories(logoStorageRoot);
            Path targetPath = logoStorageRoot.resolve(storedFileName).normalize();
            if (!targetPath.startsWith(logoStorageRoot)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid logo storage path");
            }
            Files.write(targetPath, bytes);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store organization logo");
        }

        org.setLogoFileName(storedFileName);
        org.setLogoContentType("jpg".equals(extension) ? MediaType.IMAGE_JPEG_VALUE : rawContentType);
        org.setLogoSize((long) bytes.length);
        org.setLogoUpdatedAt(OffsetDateTime.now());
        Organization saved = organizationRepository.saveAndFlush(org);

        deleteStoredFileQuietly(previousFileName);
        return saved;
    }

    @Transactional(readOnly = true)
    public LogoContent getLogoContent(String orgEmail) {
        Organization org = requireActiveOrganization(orgEmail);
        return getLogoContentForOrganization(org);
    }

    @Transactional(readOnly = true)
    public LogoContent getLogoContentForOrganization(Organization org) {
        String fileName = org.getLogoFileName();
        if (fileName == null || fileName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization logo not found");
        }

        Path resolved = logoStorageRoot.resolve(fileName).normalize();
        if (!resolved.startsWith(logoStorageRoot) || !Files.exists(resolved)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization logo file not found");
        }

        try {
            byte[] data = Files.readAllBytes(resolved);
            MediaType mediaType = MediaType.IMAGE_PNG;
            if (org.getLogoContentType() != null && !org.getLogoContentType().isBlank()) {
                mediaType = MediaType.parseMediaType(org.getLogoContentType());
            }
            return new LogoContent(data, mediaType, fileName);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to load organization logo");
        }
    }

    @Transactional
    public OrganizationResponse deleteLogo(String orgEmail) {
        Organization org = requireActiveOrganization(orgEmail);
        String previousFileName = org.getLogoFileName();

        org.setLogoFileName(null);
        org.setLogoContentType(null);
        org.setLogoSize(null);
        org.setLogoUpdatedAt(null);
        Organization saved = organizationRepository.saveAndFlush(org);

        deleteStoredFileQuietly(previousFileName);
        if (auditService != null) {
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.LOGO_REMOVED,
                    orgEmail,
                    "Organization logo removed"
            );
        }
        return organizationAuthService.toResponse(saved);
    }

    @Transactional
    public OrganizationResponse updateNotificationPreferences(
            String orgEmail,
            OrganizationNotificationPreferencesRequest request) {
        Organization org = requireActiveOrganization(orgEmail);
        org.setNotifyEmployeeActivity(request.notifyEmployeeActivity());
        org.setNotifyAnalyticsUpdates(request.notifyAnalyticsUpdates());
        org.setNotifyAccountAlerts(request.notifyAccountAlerts());

        Organization saved = organizationRepository.saveAndFlush(org);
        return organizationAuthService.toResponse(saved);
    }

    @Transactional
    public void changePassword(String orgEmail, PasswordChangeRequest request) {
        Organization org = requireActiveOrganization(orgEmail);
        if (!passwordEncoder.matches(request.currentPassword(), org.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New passwords do not match");
        }
        org.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        organizationRepository.saveAndFlush(org);
    }

    @Transactional
    public void deactivateOrganization(String orgEmail, OrganizationDeactivateRequest request) {
        Organization org = requireActiveOrganization(orgEmail);
        if (!passwordEncoder.matches(request.currentPassword(), org.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        // Preserve organization record, employee links, and historical activity records; only mark INACTIVE.
        org.setStatus(OrganizationStatus.INACTIVE);
        Organization saved = organizationRepository.saveAndFlush(org);
        if (auditService != null) {
            auditService.recordSystemAction(
                    saved,
                    OrganizationAuditAction.ORGANIZATION_DEACTIVATED,
                    orgEmail,
                    "Organization account self-deactivated"
            );
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_STATUS_CHANGED",
                    "ORGANIZATIONS",
                    AdminEmailNotificationEvent.Severity.WARNING,
                    "admin_email_org_self_deact_" + saved.getId() + "_" + System.currentTimeMillis() / 5000,
                    "Organization Self-Deactivated — " + saved.getOrganizationName(),
                    "Organization Account Self-Deactivated",
                    saved.getOrganizationName() + " deactivated its own organization account.",
                    Map.of(
                            "Organization Name", saved.getOrganizationName(),
                            "Organization Email", saved.getEmail(),
                            "New Status", "INACTIVE",
                            "Initiated By", orgEmail
                    ),
                    "Open Organization Details",
                    "/admin/organizations/" + saved.getId(),
                    "All historical organization and employee emission records are preserved.",
                    OffsetDateTime.now()
            ));
        }
    }

    private Organization requireActiveOrganization(String orgEmail) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This organization account is inactive");
        }
        return org;
    }

    public void deleteStoredLogoFileQuietly(String fileName) {
        deleteStoredFileQuietly(fileName);
    }

    private void deleteStoredFileQuietly(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        try {
            Path resolved = logoStorageRoot.resolve(fileName).normalize();
            if (resolved.startsWith(logoStorageRoot)) {
                Files.deleteIfExists(resolved);
            }
        } catch (IOException ignored) {
            // Non-fatal cleanup failure
        }
    }

    private boolean hasValidImageSignature(byte[] bytes, String extension) {
        if (bytes == null || bytes.length < 12) {
            return false;
        }
        return switch (extension) {
            case "png" -> (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4E
                    && bytes[3] == 0x47
                    && bytes[4] == 0x0D
                    && bytes[5] == 0x0A
                    && bytes[6] == 0x1A
                    && bytes[7] == 0x0A;
            case "jpg" -> (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "webp" -> bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    private String trimToNull(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        return value.trim();
    }
}
