package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.ActivityResponse;
import com.carbon.carbondet.dto.AdminActivityResponse;
import com.carbon.carbondet.dto.AdminUserResponse;
import com.carbon.carbondet.dto.AdminUserUpdateRequest;
import com.carbon.carbondet.entity.ActivityLog;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.repository.ActivityLogRepository;
import com.carbon.carbondet.repository.GoalRepository;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserBadgeRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class AdminService {
    private final UserRepository userRepository;
    private final ActivityLogRepository activityRepository;
    private final GoalRepository goalRepository;
    private final UserBadgeRepository userBadgeRepository;
    private final PasswordEncoder passwordEncoder;
    private final CacheInvalidationService cacheInvalidationService;
    private NotificationService notificationService;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;
    private OrganizationEmployeeRepository organizationEmployeeRepository;
    private OrganizationRepository organizationRepository;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Autowired(required = false)
    public void setOrganizationEmployeeRepository(OrganizationEmployeeRepository organizationEmployeeRepository) {
        this.organizationEmployeeRepository = organizationEmployeeRepository;
    }

    @Autowired(required = false)
    public void setOrganizationRepository(OrganizationRepository organizationRepository) {
        this.organizationRepository = organizationRepository;
    }

    public AdminService(UserRepository userRepository, ActivityLogRepository activityRepository,
                        GoalRepository goalRepository, UserBadgeRepository userBadgeRepository) {
        this(userRepository, activityRepository, goalRepository, userBadgeRepository, null, null);
    }

    public AdminService(UserRepository userRepository, ActivityLogRepository activityRepository,
                        GoalRepository goalRepository, UserBadgeRepository userBadgeRepository,
                        CacheInvalidationService cacheInvalidationService) {
        this(userRepository, activityRepository, goalRepository, userBadgeRepository, null, cacheInvalidationService);
    }

    public AdminService(UserRepository userRepository, ActivityLogRepository activityRepository,
                        GoalRepository goalRepository, UserBadgeRepository userBadgeRepository,
                        PasswordEncoder passwordEncoder) {
        this(userRepository, activityRepository, goalRepository, userBadgeRepository, passwordEncoder, null);
    }

    @Autowired
    public AdminService(UserRepository userRepository, ActivityLogRepository activityRepository,
                        GoalRepository goalRepository, UserBadgeRepository userBadgeRepository,
                        @Autowired(required = false) PasswordEncoder passwordEncoder,
                        @Autowired(required = false) CacheInvalidationService cacheInvalidationService) {
        this.userRepository = userRepository;
        this.activityRepository = activityRepository;
        this.goalRepository = goalRepository;
        this.userBadgeRepository = userBadgeRepository;
        this.passwordEncoder = passwordEncoder;
        this.cacheInvalidationService = cacheInvalidationService;
    }

    @SuppressWarnings("null")
    public Map<String, Object> overview(LocalDate from, LocalDate to) {
        LocalDate start = from == null ? LocalDate.now().minusDays(29) : from;
        LocalDate end = to == null ? LocalDate.now() : to;
        List<User> users = userRepository.findAll();
        List<ActivityLog> activities = activityRepository.findAll().stream()
                .filter(activity -> !activity.getLogDate().isBefore(start) && !activity.getLogDate().isAfter(end))
                .toList();
        BigDecimal totalEmissions = sum(activities);
        Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> dailyTotals = new LinkedHashMap<>();
        activities.forEach(activity -> {
            categoryTotals.merge(activity.getCategory(), activity.getCo2eKg(), BigDecimal::add);
            dailyTotals.merge(activity.getLogDate(), activity.getCo2eKg(), BigDecimal::add);
        });
        List<Map<String, Object>> trend = new ArrayList<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", d.toString());
            point.put("emissions", dailyTotals.getOrDefault(d, BigDecimal.ZERO));
            trend.add(point);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRegisteredUsers", (long) users.size());
        result.put("activeUsers", users.stream().filter(User::isActive).count());
        result.put("inactiveUsers", users.stream().filter(u -> !u.isActive()).count());
        result.put("totalActivities", (long) activities.size());
        result.put("totalEmissions", totalEmissions);
        result.put("averageEmissionsPerUser", users.isEmpty() ? BigDecimal.ZERO
                : totalEmissions.divide(BigDecimal.valueOf(users.size()), 2, RoundingMode.HALF_UP));
        result.put("activitiesToday", activities.stream().filter(a -> a.getLogDate().isEqual(LocalDate.now())).count());
        result.put("newUsersThisMonth", users.stream()
                .filter(u -> u.getCreatedAt() != null && !u.getCreatedAt().isBefore(LocalDate.now().withDayOfMonth(1).atStartOfDay().atOffset(ZoneOffset.UTC)))
                .count());
        result.put("emissionTrend", trend);
        result.put("emissionsByCategory", categoryTotals);
        result.put("mostActiveUsers", users.stream()
                .map(user -> AdminUserResponse.from(user, activities.stream().filter(a -> a.getUser().getId().equals(user.getId())).count(),
                        sum(activities.stream().filter(a -> a.getUser().getId().equals(user.getId())).toList())))
                .sorted(Comparator.comparingLong(AdminUserResponse::totalActivities).reversed())
                .limit(10)
                .toList());
        return result;
    }

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> users(String search, Role role, Boolean active, Pageable pageable) {
        String query = search == null ? "" : search.trim();
        Page<User> userPage = userRepository.searchAdminUsers(query, role, active, pageable);
        List<User> pageUsers = userPage.getContent();

        if (pageUsers.isEmpty()) {
            return userPage.map(this::userSummary);
        }

        List<Long> userIds = pageUsers.stream()
                .map(User::getId)
                .filter(Objects::nonNull)
                .toList();

        List<String> lowerEmails = pageUsers.stream()
                .map(User::getEmail)
                .filter(e -> e != null && !e.isBlank())
                .map(e -> e.trim().toLowerCase())
                .distinct()
                .toList();

        Map<Long, Organization> employeeOrgByUserId = new LinkedHashMap<>();
        if (organizationEmployeeRepository != null && !userIds.isEmpty()) {
            for (OrganizationEmployee oe : organizationEmployeeRepository.findAllByUserIdInWithOrganization(userIds)) {
                if (oe.getUser() != null && oe.getOrganization() != null) {
                    employeeOrgByUserId.put(oe.getUser().getId(), oe.getOrganization());
                }
            }
        }

        Map<String, Organization> orgByEmail = new LinkedHashMap<>();
        if (organizationRepository != null && !lowerEmails.isEmpty()) {
            for (Organization org : organizationRepository.findAllByEmailInIgnoreCase(lowerEmails)) {
                if (org.getEmail() != null) {
                    orgByEmail.put(org.getEmail().trim().toLowerCase(), org);
                }
            }
        }

        return userPage.map(user -> {
            List<ActivityLog> activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(user.getId());
            return buildUserResponse(user, activities.size(), sum(activities), employeeOrgByUserId, orgByEmail);
        });
    }

    @Transactional(readOnly = true)
    public Map<String, Object> userDetails(Long id) {
        User user = findUser(id);
        List<ActivityLog> activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("user", userSummary(user));
        result.put("activities", activities.stream().map(ActivityResponse::from).toList());

        // Safe goal mapping avoiding NPE
        List<Map<String, Object>> goalList = goalRepository.findAllByUserIdOrderByStartDateDesc(id).stream().map(goal -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", goal.getId());
            map.put("title", goal.getTitle());
            map.put("status", goal.getStatus() != null ? goal.getStatus().name() : "ACTIVE");
            map.put("targetValue", goal.getTargetValue());
            map.put("currentValue", goal.getCurrentValue());
            map.put("startDate", goal.getStartDate());
            map.put("endDate", goal.getEndDate());
            return map;
        }).toList();
        result.put("goals", goalList);

        // Safe badge mapping avoiding NPE and LazyInitializationException
        List<Map<String, Object>> badgeList = userBadgeRepository.findAllByUserIdOrderByEarnedAtDesc(id).stream().map(ub -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("id", ub.getId());
            map.put("name", ub.getBadge() != null ? ub.getBadge().getName() : "Badge");
            map.put("earnedAt", ub.getEarnedAt());
            return map;
        }).toList();
        result.put("badges", badgeList);

        // Date-based emission aggregations
        result.put("dailyEmissions", sumOn(activities, LocalDate.now()));
        result.put("weeklyEmissions", sumOn(activities, LocalDate.now().minusDays(6)));
        result.put("monthlyEmissions", sumOn(activities, LocalDate.now().withDayOfMonth(1)));

        // Category-wise summary
        Map<String, Long> categoryCounts = new LinkedHashMap<>();
        Map<String, BigDecimal> categoryEmissions = new LinkedHashMap<>();
        for (ActivityLog activity : activities) {
            String cat = activity.getCategory() != null ? activity.getCategory().toUpperCase() : "OTHER";
            categoryCounts.put(cat, categoryCounts.getOrDefault(cat, 0L) + 1L);
            BigDecimal co2 = activity.getCo2eKg() != null ? activity.getCo2eKg() : BigDecimal.ZERO;
            categoryEmissions.put(cat, categoryEmissions.getOrDefault(cat, BigDecimal.ZERO).add(co2));
        }
        result.put("categoryCounts", categoryCounts);
        result.put("categoryEmissions", categoryEmissions);

        return result;
    }

    @Transactional
    public AdminUserResponse updateUser(Long id, AdminUserUpdateRequest request) {
        User user = findUser(id);

        String newEmail = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailAndIdNot(newEmail, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered to another user");
        }

        String oldEmail = user.getEmail();
        user.setName(request.name().trim());
        user.setEmail(newEmail);

        if (request.password() != null && !request.password().isBlank()) {
            if (request.password().length() < 8) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters");
            }
            if (passwordEncoder != null) {
                user.setPasswordHash(passwordEncoder.encode(request.password()));
            }
        }

        User saved = userRepository.save(user);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(oldEmail);
            cacheInvalidationService.evictEmailMapping(newEmail);
            cacheInvalidationService.evictUserCaches(id);
        }

        return userSummary(saved);
    }

    @Transactional(readOnly = true)
    public Page<AdminActivityResponse> activities(Pageable pageable) {
        return activityRepository.findAllByOrderByLogDateDescCreatedAtDesc(pageable).map(AdminActivityResponse::from);
    }

    public Map<String, Object> analytics(LocalDate from, LocalDate to) {
        return overview(from, to);
    }

    @Transactional
    public AdminUserResponse setStatus(Long id, boolean active) {
        User user = findUser(id);
        if (!active && user.getRole() == Role.ADMIN && userRepository.countByRole(Role.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last administrator cannot be deactivated");
        }
        user.setActive(active);
        User saved = userRepository.save(user);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictLeaderboardCache();
        }
        if (notificationService != null) {
            notificationService.notifyAdmins(
                    "USERS",
                    "ADMIN_USER_STATUS",
                    active ? "User Account Activated" : "User Account Deactivated",
                    saved.getName() + " (" + saved.getEmail() + ") was marked " + (active ? "active." : "inactive."),
                    "notificationsModule.events.adminUserStatus",
                    Map.of("name", saved.getName(), "status", active ? "ACTIVE" : "INACTIVE"),
                    "USER",
                    saved.getId(),
                    "/admin/users",
                    "admin_user_status_" + saved.getId() + "_" + System.currentTimeMillis()
            );
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_USER_STATUS_CHANGED",
                    "USERS",
                    active ? AdminEmailNotificationEvent.Severity.SUCCESS : AdminEmailNotificationEvent.Severity.WARNING,
                    "admin_email_user_status_" + saved.getId() + "_" + (active ? "ACTIVE" : "INACTIVE"),
                    "User Account " + (active ? "Activated" : "Deactivated") + " — Carbon Tracker",
                    "User Account " + (active ? "Activated" : "Deactivated"),
                    "The status of " + saved.getName() + "'s account was updated to " + (active ? "ACTIVE" : "INACTIVE") + ".",
                    Map.of(
                            "User Name", saved.getName(),
                            "User Email", saved.getEmail(),
                            "Role", saved.getRole() != null ? saved.getRole().name() : "USER",
                            "New Status", active ? "Active" : "Inactive"
                    ),
                    "Review User Accounts",
                    "/admin/users",
                    active ? "The user can now sign in to Carbon Tracker." : "The user is blocked from signing in until reactivated.",
                    java.time.OffsetDateTime.now()
            ));
        }
        return userSummary(saved);
    }

    @Transactional
    public AdminUserResponse setRole(Long id, Role role) {
        if (role == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Role is required");
        }
        User user = findUser(id);
        if (role != Role.ADMIN && user.getRole() == Role.ADMIN && userRepository.countByRole(Role.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last administrator cannot be demoted");
        }
        user.setRole(role);
        User saved = userRepository.save(user);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictLeaderboardCache();
        }
        if (notificationService != null) {
            notificationService.notifyAdmins(
                    "USERS",
                    "ADMIN_USER_ROLE",
                    "User Role Updated",
                    saved.getName() + "'s role was updated to " + role.name() + ".",
                    "notificationsModule.events.adminUserRole",
                    Map.of("name", saved.getName(), "role", role.name()),
                    "USER",
                    saved.getId(),
                    "/admin/users",
                    "admin_user_role_" + saved.getId() + "_" + System.currentTimeMillis()
            );
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_USER_ROLE_CHANGED",
                    "SECURITY",
                    AdminEmailNotificationEvent.Severity.WARNING,
                    "admin_email_user_role_" + saved.getId() + "_" + role.name(),
                    "User Role Updated — Carbon Tracker",
                    "User Role Changed to " + role.name(),
                    saved.getName() + "'s platform role was updated to " + role.name() + ".",
                    Map.of(
                            "User Name", saved.getName(),
                            "User Email", saved.getEmail(),
                            "New Role", role.name()
                    ),
                    "Open User Management",
                    "/admin/users",
                    "Role changes affect platform access privileges. Review this action if unexpected.",
                    java.time.OffsetDateTime.now()
            ));
        }
        return userSummary(saved);
    }

    @Transactional
    public void delete(Long id) {
        User user = findUser(id);
        if (user.getRole() == Role.ADMIN && userRepository.countByRole(Role.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The last administrator cannot be deleted");
        }
        String userEmail = user.getEmail();
        userRepository.delete(user);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(userEmail);
            cacheInvalidationService.evictUserCaches(id);
        }
    }

    private AdminUserResponse userSummary(User user) {
        List<ActivityLog> activities = activityRepository.findAllByUserIdOrderByLogDateDescCreatedAtDesc(user.getId());
        Map<Long, Organization> employeeOrgByUserId = new LinkedHashMap<>();
        if (organizationEmployeeRepository != null && user.getId() != null) {
            organizationEmployeeRepository.findByUserIdWithOrganization(user.getId())
                    .ifPresent(oe -> {
                        if (oe.getOrganization() != null) {
                            employeeOrgByUserId.put(user.getId(), oe.getOrganization());
                        }
                    });
        }
        Map<String, Organization> orgByEmail = new LinkedHashMap<>();
        if (organizationRepository != null && user.getEmail() != null && !user.getEmail().isBlank()) {
            String normalizedEmail = user.getEmail().trim().toLowerCase();
            organizationRepository.findByEmailIgnoreCase(normalizedEmail)
                    .ifPresent(org -> orgByEmail.put(normalizedEmail, org));
        }
        return buildUserResponse(user, activities.size(), sum(activities), employeeOrgByUserId, orgByEmail);
    }

    private AdminUserResponse buildUserResponse(
            User user,
            long totalActivities,
            BigDecimal totalEmissions,
            Map<Long, Organization> employeeOrgByUserId,
            Map<String, Organization> orgByEmail) {
        String normalizedEmail = user.getEmail() != null ? user.getEmail().trim().toLowerCase() : "";
        Organization matchedOrg = orgByEmail.get(normalizedEmail);
        if (matchedOrg != null || (user.getRole() != null && "ORGANIZATION".equalsIgnoreCase(user.getRole().name()))) {
            return AdminUserResponse.from(
                    user,
                    totalActivities,
                    totalEmissions,
                    "ORGANIZATION",
                    matchedOrg != null ? matchedOrg.getId() : null,
                    matchedOrg != null ? matchedOrg.getOrganizationName() : null
            );
        }

        Organization employeeOrg = employeeOrgByUserId.get(user.getId());
        if (employeeOrg != null) {
            return AdminUserResponse.from(
                    user,
                    totalActivities,
                    totalEmissions,
                    "EMPLOYEE",
                    employeeOrg.getId(),
                    employeeOrg.getOrganizationName()
            );
        }

        return AdminUserResponse.from(user, totalActivities, totalEmissions, "INDIVIDUAL", null, null);
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    @SuppressWarnings("null")
    private BigDecimal sum(List<ActivityLog> activities) {
        return activities.stream()
                .map(ActivityLog::getCo2eKg)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumOn(List<ActivityLog> activities, LocalDate from) {
        LocalDate to = LocalDate.now();
        return sum(activities.stream()
                .filter(activity -> activity.getLogDate() != null
                        && !activity.getLogDate().isBefore(from)
                        && !activity.getLogDate().isAfter(to))
                .toList());
    }
}
