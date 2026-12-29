package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.AdminPreferencesUpdateRequest;
import com.carbon.carbondet.dto.AdminProfileResponse;
import com.carbon.carbondet.dto.AdminProfileResponse.AdminActivityItem;
import com.carbon.carbondet.dto.AdminProfileResponse.AdminNotificationPreferences;
import com.carbon.carbondet.dto.AdminProfileUpdateRequest;
import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.entity.OrganizationAuditLog;
import com.carbon.carbondet.entity.OrganizationVerificationHistory;
import com.carbon.carbondet.entity.SupportTicketHistory;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.OrganizationAuditLogRepository;
import com.carbon.carbondet.repository.OrganizationVerificationHistoryRepository;
import com.carbon.carbondet.repository.SupportTicketHistoryRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AdminProfileService {

    private static final long MAX_PHOTO_SIZE_BYTES = 2L * 1024 * 1024; // 2 MB
    private static final Map<String, String> ALLOWED_MIME_TO_EXT = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/webp", "webp"
    );

    public record PhotoContent(byte[] data, MediaType mediaType, String fileName) {}

    private final UserRepository userRepository;
    private final AuthService authService;
    private final CacheInvalidationService cacheInvalidationService;
    private final OrganizationAuditLogRepository organizationAuditLogRepository;
    private final OrganizationVerificationHistoryRepository verificationHistoryRepository;
    private final SupportTicketHistoryRepository supportTicketHistoryRepository;
    private final Path avatarStorageRoot;

    @Autowired
    public AdminProfileService(
            UserRepository userRepository,
            AuthService authService,
            @Autowired(required = false) CacheInvalidationService cacheInvalidationService,
            @Autowired(required = false) OrganizationAuditLogRepository organizationAuditLogRepository,
            @Autowired(required = false) OrganizationVerificationHistoryRepository verificationHistoryRepository,
            @Autowired(required = false) SupportTicketHistoryRepository supportTicketHistoryRepository,
            @Value("${carbon.upload.admin-avatar-dir:uploads/admin-avatars}") String avatarStorageDir) {
        this.userRepository = userRepository;
        this.authService = authService;
        this.cacheInvalidationService = cacheInvalidationService;
        this.organizationAuditLogRepository = organizationAuditLogRepository;
        this.verificationHistoryRepository = verificationHistoryRepository;
        this.supportTicketHistoryRepository = supportTicketHistoryRepository;
        this.avatarStorageRoot = Paths.get(avatarStorageDir).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public AdminProfileResponse getProfile(String authenticatedEmail) {
        User admin = requireAdmin(authenticatedEmail);
        return toResponse(admin);
    }

    @Transactional
    public AdminProfileResponse updateProfile(String authenticatedEmail, AdminProfileUpdateRequest request) {
        User admin = requireAdmin(authenticatedEmail);
        admin.setName(request.name().trim());
        admin.setPhone(normalizeOptionalPhone(request.phone()));
        User saved = userRepository.save(admin);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(saved.getEmail());
            cacheInvalidationService.evictUserCaches(saved.getId());
        }
        return toResponse(saved);
    }

    @Transactional
    public void changePassword(String authenticatedEmail, PasswordChangeRequest request) {
        User admin = requireAdmin(authenticatedEmail);
        authService.changePassword(admin.getId(), request);
    }

    @Transactional
    public AdminProfileResponse updatePreferences(String authenticatedEmail, AdminPreferencesUpdateRequest request) {
        User admin = requireAdmin(authenticatedEmail);
        if (request.preferredLanguage() != null && !request.preferredLanguage().isBlank()) {
            admin.setPreferredLanguage(EmailTemplateLocalization.normalizeLanguage(request.preferredLanguage()));
        }
        if (request.adminEmailNotifications() != null) {
            admin.setAdminEmailNotifications(request.adminEmailNotifications());
        }
        if (request.adminInAppNotifications() != null) {
            admin.setAdminInAppNotifications(request.adminInAppNotifications());
        }
        if (request.orgVerificationNotifications() != null) {
            admin.setAdminOrgVerificationNotifications(request.orgVerificationNotifications());
        }
        if (request.supportTicketNotifications() != null) {
            admin.setAdminSupportTicketNotifications(request.supportTicketNotifications());
        }
        User saved = userRepository.save(admin);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(saved.getEmail());
            cacheInvalidationService.evictUserCaches(saved.getId());
        }
        return toResponse(saved);
    }

    @Transactional
    public AdminProfileResponse uploadProfilePhoto(String authenticatedEmail, MultipartFile file) {
        User admin = requireAdmin(authenticatedEmail);
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please select an image file to upload");
        }
        if (file.getSize() > MAX_PHOTO_SIZE_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Profile photo size must not exceed 2 MB");
        }

        String rawContentType = file.getContentType() != null
                ? file.getContentType().trim().toLowerCase(Locale.ROOT)
                : "";
        String extension = ALLOWED_MIME_TO_EXT.get(rawContentType);
        if (extension == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unsupported image format. Allowed formats: PNG, JPG, JPEG, WebP");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read uploaded profile photo");
        }

        if (!hasValidImageSignature(bytes, extension)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Uploaded file content does not match PNG, JPG, JPEG, or WebP format");
        }

        String previousFileName = admin.getProfilePhotoFileName();
        String storedFileName = "admin-" + admin.getId() + "-" + UUID.randomUUID() + "." + extension;

        try {
            Files.createDirectories(avatarStorageRoot);
            Path targetPath = avatarStorageRoot.resolve(storedFileName).normalize();
            if (!targetPath.startsWith(avatarStorageRoot)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid profile photo storage path");
            }
            Files.write(targetPath, bytes);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store profile photo");
        }

        admin.setProfilePhotoFileName(storedFileName);
        admin.setProfilePhotoContentType("jpg".equals(extension) ? MediaType.IMAGE_JPEG_VALUE : rawContentType);
        admin.setProfilePhotoUpdatedAt(OffsetDateTime.now());
        User saved = userRepository.save(admin);

        deleteStoredFileQuietly(previousFileName);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PhotoContent getProfilePhoto(String authenticatedEmail) {
        User admin = requireAdmin(authenticatedEmail);
        String fileName = admin.getProfilePhotoFileName();
        if (fileName == null || fileName.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile photo not found");
        }

        Path resolved = avatarStorageRoot.resolve(fileName).normalize();
        if (!resolved.startsWith(avatarStorageRoot) || !Files.exists(resolved)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile photo file not found");
        }

        try {
            byte[] data = Files.readAllBytes(resolved);
            MediaType mediaType = MediaType.IMAGE_PNG;
            if (admin.getProfilePhotoContentType() != null && !admin.getProfilePhotoContentType().isBlank()) {
                mediaType = MediaType.parseMediaType(admin.getProfilePhotoContentType());
            }
            return new PhotoContent(data, mediaType, fileName);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to load profile photo");
        }
    }

    @Transactional
    public AdminProfileResponse deleteProfilePhoto(String authenticatedEmail) {
        User admin = requireAdmin(authenticatedEmail);
        String previousFileName = admin.getProfilePhotoFileName();
        admin.setProfilePhotoFileName(null);
        admin.setProfilePhotoContentType(null);
        admin.setProfilePhotoUpdatedAt(null);
        User saved = userRepository.save(admin);
        deleteStoredFileQuietly(previousFileName);
        return toResponse(saved);
    }

    private User requireAdmin(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User user = userRepository.findByEmail(email.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
        if (user.getRole() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access required");
        }
        return user;
    }

    private AdminProfileResponse toResponse(User admin) {
        String lang = (admin.getPreferredLanguage() != null && !admin.getPreferredLanguage().isBlank())
                ? admin.getPreferredLanguage()
                : "en";
        boolean hasPhoto = admin.getProfilePhotoFileName() != null && !admin.getProfilePhotoFileName().isBlank();
        AdminNotificationPreferences prefs = new AdminNotificationPreferences(
                admin.isAdminEmailNotifications(),
                admin.isAdminInAppNotifications(),
                admin.isAdminOrgVerificationNotifications(),
                admin.isAdminSupportTicketNotifications(),
                true
        );
        List<AdminActivityItem> activity = loadRecentAdminActivity(admin.getId());
        return new AdminProfileResponse(
                admin.getId(),
                admin.getName(),
                admin.getEmail(),
                admin.getPhone(),
                admin.getRole().name(),
                admin.isActive(),
                lang,
                hasPhoto,
                admin.getProfilePhotoUpdatedAt(),
                admin.getCreatedAt(),
                admin.getUpdatedAt(),
                admin.getLastLoginAt(),
                prefs,
                activity
        );
    }

    private List<AdminActivityItem> loadRecentAdminActivity(Long adminId) {
        List<AdminActivityItem> items = new ArrayList<>();
        PageRequest limit = PageRequest.of(0, 6);

        if (organizationAuditLogRepository != null) {
            for (OrganizationAuditLog logEntry : organizationAuditLogRepository.findRecentByActorAdminId(adminId, limit)) {
                String orgName = logEntry.getOrganization() != null ? logEntry.getOrganization().getOrganizationName() : "Organization";
                items.add(new AdminActivityItem(
                        "audit-" + logEntry.getId(),
                        "ORGANIZATION_AUDIT",
                        logEntry.getActionType() != null ? logEntry.getActionType().name() : "AUDIT",
                        orgName,
                        logEntry.getSummary(),
                        logEntry.getCreatedAt()
                ));
            }
        }

        if (verificationHistoryRepository != null) {
            for (OrganizationVerificationHistory hist : verificationHistoryRepository.findRecentByActorAdminId(adminId, limit)) {
                String orgName = hist.getOrganization() != null ? hist.getOrganization().getOrganizationName() : "Organization";
                String prev = hist.getPreviousStatus() != null ? hist.getPreviousStatus().name() : "NEW";
                String next = hist.getNewStatus() != null ? hist.getNewStatus().name() : "";
                String summary = String.format("Verification status changed from %s to %s", prev, next);
                items.add(new AdminActivityItem(
                        "verif-" + hist.getId(),
                        "ORGANIZATION_VERIFICATION",
                        "VERIFICATION_" + next,
                        orgName,
                        summary,
                        hist.getCreatedAt()
                ));
            }
        }

        if (supportTicketHistoryRepository != null) {
            for (SupportTicketHistory hist : supportTicketHistoryRepository.findRecentByChangedById(adminId, limit)) {
                String ticketNum = hist.getTicket() != null ? hist.getTicket().getTicketNumber() : "Ticket";
                String next = hist.getNewStatus() != null ? hist.getNewStatus().name() : "";
                String summary = String.format("Ticket %s moved to %s", ticketNum, next);
                items.add(new AdminActivityItem(
                        "ticket-" + hist.getId(),
                        "SUPPORT_TICKET",
                        "TICKET_" + next,
                        ticketNum,
                        summary,
                        hist.getCreatedAt()
                ));
            }
        }

        return items.stream()
                .sorted(Comparator.comparing(
                        AdminActivityItem::timestamp,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(10)
                .toList();
    }

    private String normalizeOptionalPhone(String rawPhone) {
        if (rawPhone == null) {
            return null;
        }
        String trimmed = rawPhone.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void deleteStoredFileQuietly(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        try {
            Path resolved = avatarStorageRoot.resolve(fileName).normalize();
            if (resolved.startsWith(avatarStorageRoot)) {
                Files.deleteIfExists(resolved);
            }
        } catch (IOException ignored) {
            // Non-fatal cleanup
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
}
