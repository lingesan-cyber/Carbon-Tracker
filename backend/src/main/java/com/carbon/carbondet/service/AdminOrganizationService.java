package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

@Service
public class AdminOrganizationService {

    private final OrganizationRepository organizationRepository;
    private final OrganizationEmployeeRepository employeeRepository;
    private final ActivityLogRepository activityLogRepository;
    private final OrganizationAuthService organizationAuthService;
    private final OrganizationProfileService organizationProfileService;
    private final OrganizationEmployeeService organizationEmployeeService;
    private final OrganizationAnalyticsService organizationAnalyticsService;
    private final OrganizationAuditService organizationAuditService;
    private final AdminService adminService;
    private NotificationService notificationService;
    private OrganizationDeletionService organizationDeletionService;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setOrganizationDeletionService(OrganizationDeletionService organizationDeletionService) {
        this.organizationDeletionService = organizationDeletionService;
    }

    public AdminOrganizationService(
            OrganizationRepository organizationRepository,
            OrganizationEmployeeRepository employeeRepository,
            ActivityLogRepository activityLogRepository,
            OrganizationAuthService organizationAuthService,
            OrganizationProfileService organizationProfileService,
            OrganizationEmployeeService organizationEmployeeService,
            OrganizationAnalyticsService organizationAnalyticsService,
            OrganizationAuditService organizationAuditService,
            AdminService adminService) {
        this.organizationRepository = organizationRepository;
        this.employeeRepository = employeeRepository;
        this.activityLogRepository = activityLogRepository;
        this.organizationAuthService = organizationAuthService;
        this.organizationProfileService = organizationProfileService;
        this.organizationEmployeeService = organizationEmployeeService;
        this.organizationAnalyticsService = organizationAnalyticsService;
        this.organizationAuditService = organizationAuditService;
        this.adminService = adminService;
    }

    @Transactional(readOnly = true)
    public AdminOrganizationSummaryResponse getSummary() {
        List<Organization> allOrgs = organizationRepository.findAll();
        long totalOrgs = allOrgs.size();
        long activeOrgs = allOrgs.stream().filter(o -> o.getStatus() == OrganizationStatus.ACTIVE).count();
        long inactiveOrgs = totalOrgs - activeOrgs;
        long totalEmployees = employeeRepository.count();

        Map<Long, BigDecimal> emissionMap = loadOrganizationEmissionMap();
        BigDecimal totalEmissions = emissionMap.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<String> industries = allOrgs.stream()
                .map(Organization::getIndustry)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();

        return new AdminOrganizationSummaryResponse(
                totalOrgs,
                activeOrgs,
                inactiveOrgs,
                totalEmployees,
                totalEmissions,
                industries
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminOrganizationListItemResponse> listOrganizations(
            String search,
            String status,
            String industry,
            String sortBy,
            String sortDir,
            int page,
            int size) {
        String query = search == null ? "" : search.trim().toLowerCase();
        String industryFilter = industry == null ? "" : industry.trim();

        OrganizationStatus statusFilter = null;
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status.trim())) {
            try {
                statusFilter = OrganizationStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid organization status filter");
            }
        }

        Map<Long, long[]> employeeCounts = loadEmployeeCountMap();
        Map<Long, BigDecimal> emissionMap = loadOrganizationEmissionMap();

        final OrganizationStatus finalStatus = statusFilter;
        List<AdminOrganizationListItemResponse> filtered = organizationRepository.findAll().stream()
                .filter(org -> {
                    if (!query.isEmpty()) {
                        String name = org.getOrganizationName() != null ? org.getOrganizationName().toLowerCase() : "";
                        String email = org.getEmail() != null ? org.getEmail().toLowerCase() : "";
                        if (!name.contains(query) && !email.contains(query)) {
                            return false;
                        }
                    }
                    if (finalStatus != null && org.getStatus() != finalStatus) {
                        return false;
                    }
                    if (!industryFilter.isEmpty()) {
                        String orgInd = org.getIndustry() != null ? org.getIndustry().trim() : "";
                        if (!orgInd.equalsIgnoreCase(industryFilter)) {
                            return false;
                        }
                    }
                    return true;
                })
                .map(org -> {
                    long[] counts = employeeCounts.getOrDefault(org.getId(), new long[]{0L, 0L});
                    BigDecimal totalCo2e = emissionMap.getOrDefault(org.getId(), BigDecimal.ZERO)
                            .setScale(2, RoundingMode.HALF_UP);
                    boolean hasLogo = org.getLogoFileName() != null && !org.getLogoFileName().isBlank();
                    return new AdminOrganizationListItemResponse(
                            org.getId(),
                            org.getOrganizationName(),
                            org.getEmail(),
                            org.getIndustry(),
                            counts[0],
                            counts[1],
                            totalCo2e,
                            org.getStatus().name(),
                            hasLogo,
                            org.getCreatedAt()
                    );
                })
                .toList();

        Comparator<AdminOrganizationListItemResponse> comparator = buildComparator(sortBy, sortDir);
        List<AdminOrganizationListItemResponse> sorted = filtered.stream().sorted(comparator).toList();

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        int start = Math.min((int) pageable.getOffset(), sorted.size());
        int end = Math.min(start + pageable.getPageSize(), sorted.size());
        return new PageImpl<>(sorted.subList(start, end), pageable, sorted.size());
    }

    @Transactional(readOnly = true)
    public AdminOrganizationDetailsResponse getOrganizationDetails(
            Long organizationId,
            String period,
            LocalDate from,
            LocalDate to,
            Long employeeUserId) {
        Organization org = findOrganization(organizationId);
        OrganizationResponse profile = organizationAuthService.toResponse(org);
        OrganizationAnalyticsResponse analytics = organizationAnalyticsService.getAnalyticsForOrganization(
                org, period, from, to, employeeUserId);
        long inactiveEmployees = Math.max(0L, profile.employeeCount() - profile.activeEmployeeCount());
        return new AdminOrganizationDetailsResponse(profile, analytics, inactiveEmployees);
    }

    @Transactional(readOnly = true)
    public List<OrganizationEmployeeResponse> listOrganizationEmployees(
            Long organizationId,
            String search,
            Boolean active) {
        Organization org = findOrganization(organizationId);
        return organizationEmployeeService.listEmployees(org.getEmail(), search, active);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOrganizationEmployeeDetails(Long organizationId, Long userId) {
        findOrganization(organizationId);
        employeeRepository.findByUserIdAndOrganizationId(userId, organizationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee not found in this organization"));
        return adminService.userDetails(userId);
    }

    @Transactional(readOnly = true)
    public OrganizationAnalyticsResponse getOrganizationAnalytics(
            Long organizationId,
            String period,
            LocalDate from,
            LocalDate to,
            Long employeeUserId) {
        Organization org = findOrganization(organizationId);
        return organizationAnalyticsService.getAnalyticsForOrganization(org, period, from, to, employeeUserId);
    }

    @Transactional
    public OrganizationResponse updateOrganizationProfile(
            Long organizationId,
            OrganizationProfileUpdateRequest request,
            String adminEmail) {
        Organization org = findOrganization(organizationId);
        String previousName = org.getOrganizationName();
        Organization saved = organizationProfileService.applyProfileUpdate(org, request);

        organizationAuditService.recordAdminAction(
                saved,
                adminEmail,
                OrganizationAuditAction.PROFILE_UPDATED,
                String.format("Organization profile updated by admin (name: '%s' -> '%s')",
                        previousName, saved.getOrganizationName())
        );
        if (notificationService != null && saved.isNotifyAccountAlerts()) {
            notificationService.notifyOrganization(
                    saved,
                    "ORGANIZATION",
                    "ORG_PROFILE_UPDATED",
                    "Organization Profile Updated",
                    "A system administrator updated your organization profile details.",
                    "notificationsModule.events.orgProfileUpdated",
                    Map.of("organizationName", saved.getOrganizationName()),
                    "ORGANIZATION",
                    saved.getId(),
                    "/org/profile",
                    "org_admin_profile_" + saved.getId() + "_" + System.currentTimeMillis()
            );
        }
        return organizationAuthService.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public OrganizationProfileService.LogoContent getOrganizationLogo(Long organizationId) {
        Organization org = findOrganization(organizationId);
        return organizationProfileService.getLogoContentForOrganization(org);
    }

    @Transactional
    public OrganizationResponse uploadOrganizationLogo(
            Long organizationId,
            MultipartFile file,
            String adminEmail) {
        Organization org = findOrganization(organizationId);
        Organization saved = organizationProfileService.applyLogoUpload(org, file);

        organizationAuditService.recordAdminAction(
                saved,
                adminEmail,
                OrganizationAuditAction.LOGO_UPDATED,
                "Organization logo updated by system administrator"
        );
        return organizationAuthService.toResponse(saved);
    }

    @Transactional
    public OrganizationResponse activateOrganization(Long organizationId, String adminEmail) {
        Organization org = findOrganization(organizationId);
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            org.setStatus(OrganizationStatus.ACTIVE);
            org = organizationRepository.saveAndFlush(org);
                    organizationAuditService.recordAdminAction(
                    org,
                    adminEmail,
                    OrganizationAuditAction.ORGANIZATION_ACTIVATED,
                    "Organization account activated by system administrator"
            );
            if (eventPublisher != null) {
                eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                        "ADMIN_ORG_STATUS_CHANGED",
                        "ORGANIZATIONS",
                        AdminEmailNotificationEvent.Severity.SUCCESS,
                        "admin_email_org_active_" + org.getId() + "_" + System.currentTimeMillis() / 5000,
                        "Organization Activated — " + org.getOrganizationName(),
                        "Organization Account Activated",
                        org.getOrganizationName() + " was activated by " + adminEmail + ".",
                        Map.of(
                                "Organization Name", org.getOrganizationName(),
                                "Organization Email", org.getEmail(),
                                "New Status", "ACTIVE",
                                "Action By", adminEmail
                        ),
                        "Open Organization Details",
                        "/admin/organizations/" + org.getId(),
                        null,
                        java.time.OffsetDateTime.now()
                ));
            }
            if (notificationService != null) {
                notificationService.notifyAdmins(
                        "ORGANIZATIONS",
                        "ADMIN_ORG_STATUS",
                        "Organization Activated",
                        org.getOrganizationName() + " was activated.",
                        "notificationsModule.events.adminOrgStatus",
                        Map.of("organizationName", org.getOrganizationName(), "status", "ACTIVE"),
                        "ORGANIZATION",
                        org.getId(),
                        "/admin/organizations/" + org.getId(),
                        "admin_org_active_" + org.getId() + "_" + System.currentTimeMillis()
                );
                if (org.isNotifyAccountAlerts()) {
                    notificationService.notifyOrganization(
                            org,
                            "ORGANIZATION",
                            "ORG_STATUS_UPDATED",
                            "Organization Account Activated",
                            "Your organization account \"" + org.getOrganizationName() + "\" is now active.",
                            "notificationsModule.events.orgStatusUpdated",
                            Map.of("organizationName", org.getOrganizationName(), "status", "ACTIVE"),
                            "ORGANIZATION",
                            org.getId(),
                            "/org/settings",
                            "org_active_" + org.getId() + "_" + System.currentTimeMillis()
                    );
                }
            }
        }
        return organizationAuthService.toResponse(org);
    }

    @Transactional
    public OrganizationResponse deactivateOrganization(Long organizationId, String adminEmail) {
        Organization org = findOrganization(organizationId);
        if (org.getStatus() != OrganizationStatus.INACTIVE) {
            // Preserve organization, employee associations, and all historical emission/goal/badge data.
            org.setStatus(OrganizationStatus.INACTIVE);
            org = organizationRepository.saveAndFlush(org);
            organizationAuditService.recordAdminAction(
                    org,
                    adminEmail,
                    OrganizationAuditAction.ORGANIZATION_DEACTIVATED,
                    "Organization account deactivated by system administrator"
            );
            if (eventPublisher != null) {
                eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                        "ADMIN_ORG_STATUS_CHANGED",
                        "ORGANIZATIONS",
                        AdminEmailNotificationEvent.Severity.WARNING,
                        "admin_email_org_inactive_" + org.getId() + "_" + System.currentTimeMillis() / 5000,
                        "Organization Deactivated — " + org.getOrganizationName(),
                        "Organization Account Deactivated",
                        org.getOrganizationName() + " was deactivated by " + adminEmail + ".",
                        Map.of(
                                "Organization Name", org.getOrganizationName(),
                                "Organization Email", org.getEmail(),
                                "New Status", "INACTIVE",
                                "Action By", adminEmail
                        ),
                        "Open Organization Details",
                        "/admin/organizations/" + org.getId(),
                        "Historical organization and employee emission records remain preserved.",
                        java.time.OffsetDateTime.now()
                ));
            }
            if (notificationService != null) {
                notificationService.notifyAdmins(
                        "ORGANIZATIONS",
                        "ADMIN_ORG_STATUS",
                        "Organization Deactivated",
                        org.getOrganizationName() + " was deactivated.",
                        "notificationsModule.events.adminOrgStatus",
                        Map.of("organizationName", org.getOrganizationName(), "status", "INACTIVE"),
                        "ORGANIZATION",
                        org.getId(),
                        "/admin/organizations/" + org.getId(),
                        "admin_org_inactive_" + org.getId() + "_" + System.currentTimeMillis()
                );
                if (org.isNotifyAccountAlerts()) {
                    notificationService.notifyOrganization(
                            org,
                            "ORGANIZATION",
                            "ORG_STATUS_UPDATED",
                            "Organization Account Deactivated",
                            "Your organization account \"" + org.getOrganizationName() + "\" was deactivated by an administrator.",
                            "notificationsModule.events.orgStatusUpdated",
                            Map.of("organizationName", org.getOrganizationName(), "status", "INACTIVE"),
                            "ORGANIZATION",
                            org.getId(),
                            "/org/settings",
                            "org_inactive_" + org.getId() + "_" + System.currentTimeMillis()
                    );
                }
            }
        }
        return organizationAuthService.toResponse(org);
    }

    @Transactional
    public AdminOrganizationDeleteResponse permanentlyDeleteOrganization(Long organizationId, String adminEmail) {
        if (organizationDeletionService == null) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Organization deletion service is not configured");
        }
        return organizationDeletionService.permanentlyDeleteOrganization(organizationId, adminEmail);
    }

    @Transactional(readOnly = true)
    public List<OrganizationAuditLogResponse> getAuditLogs(Long organizationId) {
        findOrganization(organizationId);
        return organizationAuditService.getOrganizationAuditLogs(organizationId);
    }

    private Organization findOrganization(Long organizationId) {
        return organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Organization not found"));
    }

    private Map<Long, long[]> loadEmployeeCountMap() {
        Map<Long, long[]> map = new HashMap<>();
        for (Object[] row : employeeRepository.countEmployeesGroupedByOrganization()) {
            Long orgId = (Long) row[0];
            long total = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            long active = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            map.put(orgId, new long[]{total, active});
        }
        return map;
    }

    private Map<Long, BigDecimal> loadOrganizationEmissionMap() {
        Map<Long, BigDecimal> map = new HashMap<>();
        for (Object[] row : activityLogRepository.sumTotalCo2eGroupedByOrganization()) {
            Long orgId = (Long) row[0];
            BigDecimal sum = row[1] != null ? (BigDecimal) row[1] : BigDecimal.ZERO;
            map.put(orgId, sum);
        }
        return map;
    }

    private Comparator<AdminOrganizationListItemResponse> buildComparator(String sortBy, String sortDir) {
        String key = sortBy == null ? "createdAt" : sortBy.trim().toLowerCase();
        boolean asc = "asc".equalsIgnoreCase(sortDir);

        Comparator<AdminOrganizationListItemResponse> comparator = switch (key) {
            case "name", "organizationname" -> Comparator.comparing(
                    AdminOrganizationListItemResponse::organizationName,
                    String.CASE_INSENSITIVE_ORDER
            );
            case "employeecount", "employees" -> Comparator.comparingLong(
                    AdminOrganizationListItemResponse::employeeCount
            ).thenComparing(AdminOrganizationListItemResponse::organizationName, String.CASE_INSENSITIVE_ORDER);
            case "totalemissions", "emissions" -> Comparator.comparing(
                    AdminOrganizationListItemResponse::totalEmissionsKg
            ).thenComparing(AdminOrganizationListItemResponse::organizationName, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(
                    AdminOrganizationListItemResponse::createdAt,
                    Comparator.nullsLast(Comparator.naturalOrder())
            ).thenComparingLong(AdminOrganizationListItemResponse::id);
        };

        return asc ? comparator : comparator.reversed();
    }
}
