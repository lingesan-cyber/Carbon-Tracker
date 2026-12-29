package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.OrganizationEmployeeCreateRequest;
import com.carbon.carbondet.dto.OrganizationEmployeeResponse;
import com.carbon.carbondet.dto.OrganizationEmployeeUpdateRequest;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationAuditAction;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.event.EmployeeCredentialsDispatchEvent;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.TemporaryPasswordGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class OrganizationEmployeeService {

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationEmployeeRepository employeeRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final ActivityLogRepository activityLogRepository;
    private final PasswordEncoder passwordEncoder;
    private final CacheInvalidationService cacheInvalidationService;
    private final ApplicationEventPublisher eventPublisher;
    private final OrganizationAuditService auditService;
    private NotificationService notificationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public OrganizationEmployeeService(
            OrganizationAuthService organizationAuthService,
            OrganizationEmployeeRepository employeeRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            PasswordEncoder passwordEncoder,
            CacheInvalidationService cacheInvalidationService) {
        this(organizationAuthService, employeeRepository, organizationRepository, userRepository,
                activityLogRepository, passwordEncoder, cacheInvalidationService, null, null);
    }

    @Autowired
    public OrganizationEmployeeService(
            OrganizationAuthService organizationAuthService,
            OrganizationEmployeeRepository employeeRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            ActivityLogRepository activityLogRepository,
            PasswordEncoder passwordEncoder,
            @Autowired(required = false) CacheInvalidationService cacheInvalidationService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher,
            @Autowired(required = false) OrganizationAuditService auditService) {
        this.organizationAuthService = organizationAuthService;
        this.employeeRepository = employeeRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.activityLogRepository = activityLogRepository;
        this.passwordEncoder = passwordEncoder;
        this.cacheInvalidationService = cacheInvalidationService;
        this.eventPublisher = eventPublisher;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<OrganizationEmployeeResponse> listEmployees(String orgEmail, String search, Boolean active) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        String normalizedSearch = search == null ? "" : search.trim();
        return employeeRepository.findByOrganizationIdWithFilters(org.getId(), normalizedSearch, active)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationEmployeeResponse getEmployee(String orgEmail, Long employeeId) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        OrganizationEmployee assoc = findOwnedEmployee(org.getId(), employeeId);
        return toResponse(assoc);
    }

    @Transactional
    public OrganizationEmployeeResponse createEmployee(String orgEmail, OrganizationEmployeeCreateRequest request) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)
                || organizationRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }

        String temporaryPassword = TemporaryPasswordGenerator.generate();
        String preferredLang = EmailTemplateLocalization.normalizeLanguage(request.preferredLanguage());

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        user.setRole(Role.USER);
        user.setActive(true);
        user.setMustChangePassword(true);
        user.setWelcomeEmailEligible(true);
        user.setPreferredLanguage(preferredLang);
        user.setEmailGoalNotifications(true);
        user.setCity(trimOrNull(request.city()));
        user.setCountry(trimOrNull(request.country()));
        User savedUser = userRepository.save(user);

        OrganizationEmployee assoc = new OrganizationEmployee();
        assoc.setOrganization(org);
        assoc.setUser(savedUser);
        assoc.setDepartment(trimOrNull(request.department()));
        assoc.setJobTitle(trimOrNull(request.jobTitle()));
        assoc.setEmployeeCode(trimOrNull(request.employeeCode()));
        OrganizationEmployee savedAssoc = employeeRepository.save(assoc);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictLeaderboardCache();
        }

        if (auditService != null) {
            auditService.recordSystemAction(
                    org,
                    OrganizationAuditAction.EMPLOYEE_CREDENTIALS_SENT,
                    orgEmail,
                    "Employee account created with temporary credentials queued for: " + savedUser.getEmail()
            );
        }

        if (notificationService != null) {
            notificationService.notifyOrganization(
                    org,
                    "EMPLOYEE_MANAGEMENT",
                    "ORG_EMPLOYEE_ADDED",
                    "New Employee Added",
                    savedUser.getName() + " (" + savedUser.getEmail() + ") was added to " + org.getOrganizationName() + ".",
                    "notificationsModule.events.orgEmployeeAdded",
                    Map.of("employeeName", savedUser.getName(), "email", savedUser.getEmail()),
                    "EMPLOYEE",
                    savedAssoc.getId(),
                    "/org/employees",
                    "org_emp_added_" + savedAssoc.getId()
            );
        }

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new EmployeeCredentialsDispatchEvent(
                    new EmailService.EmployeeCredentialEmailData(
                            savedUser.getEmail(),
                            savedUser.getName(),
                            savedAssoc.getEmployeeCode(),
                            org.getOrganizationName(),
                            savedAssoc.getDepartment(),
                            savedAssoc.getJobTitle(),
                            temporaryPassword,
                            savedUser.getPreferredLanguage(),
                            false
                    )
            ));
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_EMPLOYEE_ADDED",
                    "ORGANIZATIONS",
                    AdminEmailNotificationEvent.Severity.INFO,
                    "admin_email_org_emp_add_" + savedAssoc.getId(),
                    "New Employee Joined " + org.getOrganizationName(),
                    "New Organization Employee Added",
                    savedUser.getName() + " joined " + org.getOrganizationName() + ".",
                    Map.of(
                            "Organization Name", org.getOrganizationName(),
                            "Employee Name", savedUser.getName(),
                            "Employee Email", savedUser.getEmail(),
                            "Department", savedAssoc.getDepartment() != null ? savedAssoc.getDepartment() : "-",
                            "Job Title", savedAssoc.getJobTitle() != null ? savedAssoc.getJobTitle() : "-"
                    ),
                    "View Organization Details",
                    "/admin/organizations/" + org.getId(),
                    "Temporary login credentials were sent separately to the employee only (never included in admin alerts).",
                    java.time.OffsetDateTime.now()
            ));
        }

        return toResponse(savedAssoc);
    }

    @Transactional
    public Map<String, Object> resendEmployeeCredentials(String orgEmail, Long employeeId) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        OrganizationEmployee assoc = findOwnedEmployee(org.getId(), employeeId);
        User user = assoc.getUser();

        String newTemporaryPassword = TemporaryPasswordGenerator.generate();
        user.setPasswordHash(passwordEncoder.encode(newTemporaryPassword));
        user.setMustChangePassword(true);
        userRepository.save(user);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(user.getEmail());
            cacheInvalidationService.evictUserCaches(user.getId());
        }

        if (auditService != null) {
            auditService.recordSystemAction(
                    org,
                    OrganizationAuditAction.EMPLOYEE_CREDENTIALS_RESENT,
                    orgEmail,
                    "Temporary credentials regenerated and resent for employee: " + user.getEmail()
            );
        }

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new EmployeeCredentialsDispatchEvent(
                    new EmailService.EmployeeCredentialEmailData(
                            user.getEmail(),
                            user.getName(),
                            assoc.getEmployeeCode(),
                            org.getOrganizationName(),
                            assoc.getDepartment(),
                            assoc.getJobTitle(),
                            newTemporaryPassword,
                            user.getPreferredLanguage(),
                            true
                    )
            ));
        }

        return Map.of(
                "message", "New temporary credentials have been sent to " + user.getEmail(),
                "email", user.getEmail()
        );
    }

    @Transactional
    public OrganizationEmployeeResponse updateEmployee(
            String orgEmail,
            Long employeeId,
            OrganizationEmployeeUpdateRequest request) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        OrganizationEmployee assoc = findOwnedEmployee(org.getId(), employeeId);
        User user = assoc.getUser();

        String previousEmail = user.getEmail();
        String newEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmailAndIdNot(newEmail, user.getId())
                || organizationRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }

        if (request.password() != null && !request.password().isBlank()) {
            if (request.password().trim().length() < 8) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters");
            }
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        user.setName(request.name().trim());
        user.setEmail(newEmail);
        user.setCity(trimOrNull(request.city()));
        user.setCountry(trimOrNull(request.country()));
        userRepository.save(user);

        assoc.setDepartment(trimOrNull(request.department()));
        assoc.setJobTitle(trimOrNull(request.jobTitle()));
        assoc.setEmployeeCode(trimOrNull(request.employeeCode()));
        OrganizationEmployee savedAssoc = employeeRepository.save(assoc);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(previousEmail);
            cacheInvalidationService.evictEmailMapping(newEmail);
            cacheInvalidationService.evictUserCaches(user.getId());
        }

        if (notificationService != null) {
            notificationService.notifyOrganization(
                    org,
                    "EMPLOYEE_MANAGEMENT",
                    "ORG_EMPLOYEE_UPDATED",
                    "Employee Details Updated",
                    "Updated profile details for employee " + user.getName() + ".",
                    "notificationsModule.events.orgEmployeeUpdated",
                    Map.of("employeeName", user.getName()),
                    "EMPLOYEE",
                    savedAssoc.getId(),
                    "/org/employees",
                    "org_emp_upd_" + savedAssoc.getId() + "_" + System.currentTimeMillis()
            );
        }

        return toResponse(savedAssoc);
    }

    @Transactional
    public OrganizationEmployeeResponse setEmployeeStatus(String orgEmail, Long employeeId, boolean active) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        OrganizationEmployee assoc = findOwnedEmployee(org.getId(), employeeId);
        User user = assoc.getUser();
        user.setActive(active);
        userRepository.save(user);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(user.getEmail());
            cacheInvalidationService.evictUserCaches(user.getId());
        }

        if (notificationService != null) {
            notificationService.notifyOrganization(
                    org,
                    "EMPLOYEE_MANAGEMENT",
                    "ORG_EMPLOYEE_STATUS",
                    active ? "Employee Activated" : "Employee Deactivated",
                    user.getName() + "'s account was marked " + (active ? "active." : "inactive."),
                    "notificationsModule.events.orgEmployeeStatus",
                    Map.of("employeeName", user.getName(), "status", active ? "ACTIVE" : "INACTIVE"),
                    "EMPLOYEE",
                    assoc.getId(),
                    "/org/employees",
                    "org_emp_status_" + assoc.getId() + "_" + System.currentTimeMillis()
            );
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_EMPLOYEE_STATUS_CHANGED",
                    "ORGANIZATIONS",
                    active ? AdminEmailNotificationEvent.Severity.INFO : AdminEmailNotificationEvent.Severity.WARNING,
                    "admin_email_org_emp_status_" + assoc.getId() + "_" + (active ? "ACTIVE" : "INACTIVE"),
                    "Employee " + (active ? "Activated" : "Deactivated") + " — " + org.getOrganizationName(),
                    "Organization Employee Status Changed",
                    user.getName() + " in " + org.getOrganizationName() + " was marked " + (active ? "ACTIVE" : "INACTIVE") + ".",
                    Map.of(
                            "Organization Name", org.getOrganizationName(),
                            "Employee Name", user.getName(),
                            "Employee Email", user.getEmail(),
                            "New Status", active ? "Active" : "Inactive"
                    ),
                    "View Organization Details",
                    "/admin/organizations/" + org.getId(),
                    null,
                    java.time.OffsetDateTime.now()
            ));
        }

        return toResponse(assoc);
    }

    @Transactional
    public void removeEmployeeFromOrganization(String orgEmail, Long employeeId) {
        Organization org = organizationAuthService.getCurrentOrganization(orgEmail);
        OrganizationEmployee assoc = findOwnedEmployee(org.getId(), employeeId);
        Long userId = assoc.getUser().getId();
        String email = assoc.getUser().getEmail();

        Long assocId = assoc.getId();
        String empName = assoc.getUser().getName();

        // Remove ONLY the organization association record; preserve historical activity records and user account.
        employeeRepository.delete(assoc);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(email);
            cacheInvalidationService.evictUserCaches(userId);
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_ORG_EMPLOYEE_REMOVED",
                    "ORGANIZATIONS",
                    AdminEmailNotificationEvent.Severity.WARNING,
                    "admin_email_org_emp_removed_" + assocId,
                    "Employee Removed from " + org.getOrganizationName(),
                    "Employee Removed from Organization",
                    empName + " was removed from " + org.getOrganizationName() + ".",
                    Map.of(
                            "Organization Name", org.getOrganizationName(),
                            "Employee Name", empName,
                            "Employee Email", email,
                            "Removed By", orgEmail
                    ),
                    "View Organization Details",
                    "/admin/organizations/" + org.getId(),
                    "The user's historical activity records remain preserved.",
                    java.time.OffsetDateTime.now()
            ));
        }
    }

    private OrganizationEmployee findOwnedEmployee(Long orgId, Long employeeId) {
        return employeeRepository.findByIdAndOrganizationId(employeeId, orgId)
                .or(() -> employeeRepository.findByUserIdAndOrganizationId(employeeId, orgId))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Employee not found in your organization"));
    }

    private String trimOrNull(String val) {
        if (val == null || val.trim().isEmpty()) return null;
        return val.trim();
    }

    private OrganizationEmployeeResponse toResponse(OrganizationEmployee assoc) {
        User u = assoc.getUser();
        Organization o = assoc.getOrganization();
        long activityCount = activityLogRepository.countByUserId(u.getId());
        BigDecimal totalEmissions = activityLogRepository.sumCo2eByUserId(u.getId());
        return new OrganizationEmployeeResponse(
                assoc.getId(),
                u.getId(),
                o.getId(),
                o.getOrganizationName(),
                u.getName(),
                u.getEmail(),
                u.isActive(),
                assoc.getDepartment(),
                assoc.getJobTitle(),
                assoc.getEmployeeCode(),
                u.getCity(),
                u.getCountry(),
                activityCount,
                totalEmissions != null ? totalEmissions : BigDecimal.ZERO,
                assoc.getCreatedAt(),
                assoc.getUpdatedAt()
        );
    }
}
