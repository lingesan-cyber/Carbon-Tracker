package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationDocument;
import com.carbon.carbondet.entity.OrganizationVerificationHistory;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.enums.OrganizationDocumentType;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.event.OrganizationVerificationApprovedEvent;
import com.carbon.carbondet.event.OrganizationVerificationRejectedEvent;
import com.carbon.carbondet.repository.OrganizationDocumentRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.OrganizationVerificationHistoryRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.*;

@Service
public class AdminOrganizationVerificationService {

    private static final Logger log = LoggerFactory.getLogger(AdminOrganizationVerificationService.class);

    private final OrganizationRepository organizationRepository;
    private final OrganizationDocumentRepository documentRepository;
    private final OrganizationVerificationHistoryRepository historyRepository;
    private final OrganizationDocumentStorageService storageService;
    private final OrganizationAuditService auditService;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private NotificationService notificationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public AdminOrganizationVerificationService(
            OrganizationRepository organizationRepository,
            OrganizationDocumentRepository documentRepository,
            OrganizationVerificationHistoryRepository historyRepository,
            OrganizationDocumentStorageService storageService,
            OrganizationAuditService auditService,
            UserRepository userRepository,
            ApplicationEventPublisher eventPublisher) {
        this.organizationRepository = organizationRepository;
        this.documentRepository = documentRepository;
        this.historyRepository = historyRepository;
        this.storageService = storageService;
        this.auditService = auditService;
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public AdminOrganizationVerificationSummaryResponse getSummary() {
        List<Organization> all = organizationRepository.findAll();
        long total = all.size();
        long pending = all.stream()
                .filter(o -> o.getVerificationStatus() == OrganizationVerificationStatus.PENDING)
                .count();
        long approved = all.stream()
                .filter(o -> o.getVerificationStatus() == OrganizationVerificationStatus.APPROVED)
                .count();
        long rejected = all.stream()
                .filter(o -> o.getVerificationStatus() == OrganizationVerificationStatus.REJECTED)
                .count();
        return new AdminOrganizationVerificationSummaryResponse(total, pending, approved, rejected);
    }

    @Transactional(readOnly = true)
    public Page<AdminOrganizationVerificationListItemResponse> listApplications(
            String search,
            String status,
            int page,
            int size) {
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        OrganizationVerificationStatus statusFilter = parseStatusFilter(status);

        Map<Long, Long> docCountMap = new HashMap<>();
        for (Object[] row : documentRepository.countDocumentsGroupedByOrganization()) {
            Long orgId = (Long) row[0];
            long count = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            docCountMap.put(orgId, count);
        }

        List<AdminOrganizationVerificationListItemResponse> items = organizationRepository.findAll().stream()
                .filter(org -> {
                    if (statusFilter != null && org.getVerificationStatus() != statusFilter) {
                        return false;
                    }
                    if (!query.isEmpty()) {
                        String orgName = lower(org.getOrganizationName());
                        String legalName = lower(org.getLegalOrganizationName());
                        String email = lower(org.getEmail());
                        String contact = lower(org.getContactPersonName());
                        String industry = lower(org.getIndustry());
                        if (!orgName.contains(query) && !legalName.contains(query)
                                && !email.contains(query) && !contact.contains(query)
                                && !industry.contains(query)) {
                            return false;
                        }
                    }
                    return true;
                })
                .sorted(Comparator
                        .comparing((Organization o) -> o.getSubmittedAt() != null ? o.getSubmittedAt() : o.getCreatedAt(),
                                Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Organization::getId, Comparator.reverseOrder()))
                .map(org -> new AdminOrganizationVerificationListItemResponse(
                        org.getId(),
                        org.getOrganizationName(),
                        org.getLegalOrganizationName() != null ? org.getLegalOrganizationName() : org.getOrganizationName(),
                        org.getEmail(),
                        org.getContactPersonName(),
                        org.getContactPhone(),
                        org.getIndustry(),
                        org.getOrganizationSize(),
                        org.getSubmittedAt() != null ? org.getSubmittedAt() : org.getCreatedAt(),
                        org.getVerificationStatus() != null
                                ? org.getVerificationStatus().name()
                                : OrganizationVerificationStatus.APPROVED.name(),
                        org.getStatus() != null ? org.getStatus().name() : OrganizationStatus.ACTIVE.name(),
                        docCountMap.getOrDefault(org.getId(), 0L)
                ))
                .toList();

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);
        int start = Math.min((int) pageable.getOffset(), items.size());
        int end = Math.min(start + pageable.getPageSize(), items.size());
        return new PageImpl<>(items.subList(start, end), pageable, items.size());
    }

    @Transactional(readOnly = true)
    public AdminOrganizationVerificationDetailResponse getApplicationDetails(Long organizationId) {
        Organization org = findOrganization(organizationId);
        return buildDetailResponse(org);
    }

    @Transactional(readOnly = true)
    public OrganizationDocumentStorageService.DocumentContent getDocumentContent(Long organizationId, Long documentId) {
        findOrganization(organizationId);
        OrganizationDocument doc = documentRepository.findByIdAndOrganizationId(documentId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Verification document not found"));
        return storageService.loadContent(doc);
    }

    @Transactional
    public AdminOrganizationVerificationDetailResponse approveApplication(Long organizationId, String adminEmail) {
        User admin = requireAdmin(adminEmail);
        Organization org = findOrganization(organizationId);

        if (org.getVerificationStatus() != OrganizationVerificationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only PENDING organization applications can be approved (current status: "
                            + org.getVerificationStatus() + ")");
        }

        OffsetDateTime now = OffsetDateTime.now();
        org.setVerificationStatus(OrganizationVerificationStatus.APPROVED);
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setReviewedAt(now);
        org.setReviewedBy(admin.getId());
        org.setRejectionReason(null);
        Organization saved = organizationRepository.saveAndFlush(org);

        OrganizationVerificationHistory history = new OrganizationVerificationHistory();
        history.setOrganization(saved);
        history.setPreviousStatus(OrganizationVerificationStatus.PENDING);
        history.setNewStatus(OrganizationVerificationStatus.APPROVED);
        history.setActorAdmin(admin);
        history.setActorEmail(admin.getEmail());
        history.setNotes("Organization verification approved by system administrator.");
        historyRepository.save(history);

        if (auditService != null) {
            auditService.recordAdminAction(
                    saved,
                    admin.getEmail(),
                    OrganizationAuditAction.VERIFICATION_APPROVED,
                    "Organization registration verified and approved by administrator"
            );
        }

        if (notificationService != null) {
            notificationService.notifyOrganization(
                    saved,
                    "ORGANIZATION",
                    "ORG_VERIFIED",
                    "Organization Account Verified & Approved",
                    "Your organization account \"" + saved.getOrganizationName() + "\" has been approved. You can now manage employees and monitor emissions.",
                    "notificationsModule.events.orgWelcome",
                    Map.of("organizationName", saved.getOrganizationName()),
                    "ORGANIZATION",
                    saved.getId(),
                    "/org/dashboard",
                    "org_verified_" + saved.getId()
            );
        }

        if (eventPublisher != null) {
            log.info("Publishing OrganizationVerificationApprovedEvent (orgId={}, notificationType=ORG_VERIFICATION_APPROVED)",
                    saved.getId());
            eventPublisher.publishEvent(new OrganizationVerificationApprovedEvent(saved.getId()));
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_VERIFICATION_APPROVED",
                    "ORGANIZATIONS",
                    AdminEmailNotificationEvent.Severity.SUCCESS,
                    "admin_email_org_approved_" + saved.getId(),
                    "Organization Approved — " + saved.getOrganizationName(),
                    "Organization Verification Approved",
                    saved.getOrganizationName() + " has been verified and approved.",
                    Map.of(
                            "Organization Name", saved.getOrganizationName(),
                            "Organization Email", saved.getEmail(),
                            "Approved By", admin.getEmail(),
                            "Verification Status", "APPROVED"
                    ),
                    "View Organization Details",
                    "/admin/organizations/" + saved.getId(),
                    "An approval confirmation email was also dispatched to the organization.",
                    now
            ));
        } else {
            log.warn("ApplicationEventPublisher is null; skipping OrganizationVerificationApprovedEvent for orgId={}",
                    saved.getId());
        }

        return buildDetailResponse(saved);
    }

    @Transactional
    public AdminOrganizationVerificationDetailResponse rejectApplication(
            Long organizationId,
            String reason,
            String adminEmail) {
        User admin = requireAdmin(adminEmail);
        if (reason == null || reason.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Rejection reason is required");
        }
        String trimmedReason = reason.trim();

        Organization org = findOrganization(organizationId);
        if (org.getVerificationStatus() != OrganizationVerificationStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Only PENDING organization applications can be rejected (current status: "
                            + org.getVerificationStatus() + ")");
        }

        OffsetDateTime now = OffsetDateTime.now();
        org.setVerificationStatus(OrganizationVerificationStatus.REJECTED);
        org.setReviewedAt(now);
        org.setReviewedBy(admin.getId());
        org.setRejectionReason(trimmedReason);
        Organization saved = organizationRepository.saveAndFlush(org);

        OrganizationVerificationHistory history = new OrganizationVerificationHistory();
        history.setOrganization(saved);
        history.setPreviousStatus(OrganizationVerificationStatus.PENDING);
        history.setNewStatus(OrganizationVerificationStatus.REJECTED);
        history.setActorAdmin(admin);
        history.setActorEmail(admin.getEmail());
        history.setNotes(trimmedReason);
        historyRepository.save(history);

        if (auditService != null) {
            auditService.recordAdminAction(
                    saved,
                    admin.getEmail(),
                    OrganizationAuditAction.VERIFICATION_REJECTED,
                    "Organization verification rejected by administrator. Reason: " + trimmedReason
            );
        }

        if (eventPublisher != null) {
            log.info("Publishing OrganizationVerificationRejectedEvent (orgId={}, notificationType=ORG_VERIFICATION_REJECTED)",
                    saved.getId());
            eventPublisher.publishEvent(new OrganizationVerificationRejectedEvent(saved.getId(), trimmedReason));
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_VERIFICATION_REJECTED",
                    "ORGANIZATIONS",
                    AdminEmailNotificationEvent.Severity.WARNING,
                    "admin_email_org_rejected_" + saved.getId(),
                    "Organization Rejected — " + saved.getOrganizationName(),
                    "Organization Verification Rejected",
                    saved.getOrganizationName() + "'s verification application was rejected.",
                    Map.of(
                            "Organization Name", saved.getOrganizationName(),
                            "Organization Email", saved.getEmail(),
                            "Reviewed By", admin.getEmail(),
                            "Verification Status", "REJECTED",
                            "Rejection Reason", trimmedReason
                    ),
                    "Open Verification Center",
                    "/admin/organization-verification/" + saved.getId(),
                    "A rejection notice email was also dispatched to the organization.",
                    now
            ));
        } else {
            log.warn("ApplicationEventPublisher is null; skipping OrganizationVerificationRejectedEvent for orgId={}",
                    saved.getId());
        }

        return buildDetailResponse(saved);
    }

    private AdminOrganizationVerificationDetailResponse buildDetailResponse(Organization org) {
        List<OrganizationDocument> docs = documentRepository.findAllByOrganizationIdOrderByUploadedAtAscIdAsc(org.getId());
        List<OrganizationVerificationHistory> history = historyRepository.findAllByOrganizationIdOrderByCreatedAtDescIdDesc(org.getId());

        Map<String, Boolean> requiredStatus = new LinkedHashMap<>();
        for (OrganizationDocumentType type : OrganizationDocumentType.values()) {
            boolean present = docs.stream().anyMatch(d -> d.getDocumentType() == type);
            requiredStatus.put(type.name(), present);
        }

        User reviewer = org.getReviewedBy() != null
                ? userRepository.findById(org.getReviewedBy()).orElse(null)
                : null;

        List<OrganizationDocumentResponse> docResponses = docs.stream()
                .map(d -> new OrganizationDocumentResponse(
                        d.getId(),
                        d.getDocumentType().name(),
                        d.getOriginalFileName(),
                        d.getContentType(),
                        d.getFileSize(),
                        d.getUploadedAt()
                ))
                .toList();

        List<OrganizationVerificationHistoryResponse> historyResponses = history.stream()
                .map(h -> new OrganizationVerificationHistoryResponse(
                        h.getId(),
                        h.getPreviousStatus() != null ? h.getPreviousStatus().name() : null,
                        h.getNewStatus().name(),
                        h.getActorAdmin() != null ? h.getActorAdmin().getId() : null,
                        h.getActorEmail(),
                        h.getNotes(),
                        h.getCreatedAt()
                ))
                .toList();

        return new AdminOrganizationVerificationDetailResponse(
                org.getId(),
                org.getOrganizationName(),
                org.getLegalOrganizationName() != null ? org.getLegalOrganizationName() : org.getOrganizationName(),
                org.getOrganizationType(),
                org.getIndustry(),
                org.getRegistrationNumber(),
                org.getTaxId(),
                org.getWebsite(),
                org.getOrganizationSize(),
                org.getContactPersonName(),
                org.getContactPersonDesignation(),
                org.getEmail(),
                org.getContactEmail(),
                org.getContactPhone(),
                org.getAlternateContactPhone(),
                org.getCountry(),
                org.getStateProvince(),
                org.getCity(),
                org.getPostalCode(),
                org.getAddress(),
                org.isConsentAccepted(),
                org.getConsentAcceptedAt(),
                org.getPreferredLanguage(),
                org.getVerificationStatus() != null
                        ? org.getVerificationStatus().name()
                        : OrganizationVerificationStatus.APPROVED.name(),
                org.getStatus() != null ? org.getStatus().name() : OrganizationStatus.ACTIVE.name(),
                org.getSubmittedAt() != null ? org.getSubmittedAt() : org.getCreatedAt(),
                org.getReviewedAt(),
                org.getReviewedBy(),
                reviewer != null ? reviewer.getName() : null,
                reviewer != null ? reviewer.getEmail() : null,
                org.getRejectionReason(),
                org.getCreatedAt(),
                org.getUpdatedAt(),
                requiredStatus,
                docResponses,
                historyResponses
        );
    }

    private OrganizationVerificationStatus parseStatusFilter(String status) {
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status.trim())) {
            return null;
        }
        try {
            return OrganizationVerificationStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid verification status filter");
        }
    }

    private Organization findOrganization(Long organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization application not found"));
    }

    private User requireAdmin(String adminEmail) {
        if (adminEmail == null || adminEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        User admin = userRepository.findByEmail(adminEmail.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Admin user not found"));
        if (admin.getRole() != Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin privileges required");
        }
        return admin;
    }

    private String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
