package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.LoginRequest;
import com.carbon.carbondet.dto.RegisterRequest;
import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.dto.ProfileUpdateRequest;
import com.carbon.carbondet.dto.UserPreferencesRequest;
import com.carbon.carbondet.dto.UserResponse;
import com.carbon.carbondet.entity.OrganizationEmployee;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.event.AdminEmailNotificationEvent;
import com.carbon.carbondet.event.UserFirstLoginEvent;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CacheInvalidationService cacheInvalidationService;
    private final OrganizationEmployeeRepository organizationEmployeeRepository;
    private final OrganizationRepository organizationRepository;
    private final ApplicationEventPublisher eventPublisher;
    private NotificationService notificationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this(userRepository, passwordEncoder, jwtService, null, null, null, null);
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            CacheInvalidationService cacheInvalidationService) {
        this(userRepository, passwordEncoder, jwtService, cacheInvalidationService, null, null, null);
    }

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            CacheInvalidationService cacheInvalidationService,
            OrganizationEmployeeRepository organizationEmployeeRepository,
            OrganizationRepository organizationRepository) {
        this(userRepository, passwordEncoder, jwtService, cacheInvalidationService,
                organizationEmployeeRepository, organizationRepository, null);
    }

    @Autowired
    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            @Autowired(required = false) CacheInvalidationService cacheInvalidationService,
            @Autowired(required = false) OrganizationEmployeeRepository organizationEmployeeRepository,
            @Autowired(required = false) OrganizationRepository organizationRepository,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.cacheInvalidationService = cacheInvalidationService;
        this.organizationEmployeeRepository = organizationEmployeeRepository;
        this.organizationRepository = organizationRepository;
        this.eventPublisher = eventPublisher;
    }

    public User register(RegisterRequest request) {

        if (userRepository.existsByEmail(request.getEmail())
                || (organizationRepository != null && organizationRepository.existsByEmailIgnoreCase(request.getEmail()))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Email already registered");
        }

        User user = new User();

        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPasswordHash(
                passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.USER);
        user.setWelcomeEmailEligible(true);

        User saved = userRepository.save(user);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictLeaderboardCache();
        }
        if (notificationService != null) {
            notificationService.notifyUser(
                    saved,
                    null,
                    "ANNOUNCEMENTS",
                    "PLATFORM_WELCOME",
                    "Welcome to Carbon Tracker!",
                    "Start by logging your daily activities, setting sustainability goals, and tracking your eco-badges.",
                    "notificationsModule.events.userWelcome",
                    Map.of("name", saved.getName()),
                    "USER",
                    saved.getId(),
                    "/dashboard",
                    "user_welcome_" + saved.getId()
            );
            notificationService.notifyAdmins(
                    "USERS",
                    "ADMIN_USER_REGISTERED",
                    "New User Registered",
                    saved.getName() + " (" + saved.getEmail() + ") registered an individual account.",
                    "notificationsModule.events.adminUserRegistered",
                    Map.of("name", saved.getName(), "email", saved.getEmail()),
                    "USER",
                    saved.getId(),
                    "/admin/users",
                    "admin_user_reg_" + saved.getId()
            );
        }
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new AdminEmailNotificationEvent(
                    "ADMIN_USER_REGISTERED",
                    "USERS",
                    AdminEmailNotificationEvent.Severity.INFO,
                    "admin_email_user_reg_" + saved.getId(),
                    "New User Registered — Carbon Tracker",
                    "New User Account Created",
                    saved.getName() + " has registered a new individual account on Carbon Tracker.",
                    java.util.Map.of(
                            "User Name", saved.getName(),
                            "User Email", saved.getEmail(),
                            "Role", saved.getRole() != null ? saved.getRole().name() : "USER",
                            "Account Status", saved.isActive() ? "Active" : "Inactive"
                    ),
                    "View User Management",
                    "/admin/users",
                    "No password or sensitive authentication data is included in this alert.",
                    java.time.OffsetDateTime.now()
            ));
        }
        return saved;
    }

    public Map<String, Object> login(LoginRequest request) {

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Invalid email or password"));

        if (!passwordEncoder.matches(
                request.getPassword(), user.getPasswordHash())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password");
        }
        if (!user.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "This account is inactive");
        }

        Optional<OrganizationEmployee> orgAssoc = organizationEmployeeRepository != null
                ? organizationEmployeeRepository.findByUserIdWithOrganization(user.getId())
                : Optional.empty();
        if (orgAssoc.isPresent()
                && (orgAssoc.get().getOrganization().getStatus() != OrganizationStatus.ACTIVE
                        || orgAssoc.get().getOrganization().getVerificationStatus() != OrganizationVerificationStatus.APPROVED)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Your organization account is not approved or is currently inactive. Please contact your administrator.");
        }

        String token = jwtService.generateToken(user.getEmail(), user.getId());

        Map<String, Object> response = new HashMap<>();
        response.put("message", "Login successful");
        response.put("token", token);
        response.put("id", user.getId());
        response.put("name", user.getName());
        response.put("email", user.getEmail());
        response.put("role", user.getRole());

        if (orgAssoc.isPresent()) {
            response.put("organizationId", orgAssoc.get().getOrganization().getId());
            response.put("organizationName", orgAssoc.get().getOrganization().getOrganizationName());
        }
        response.put("mustChangePassword", user.isMustChangePassword());
        response.put("preferredLanguage",
                (user.getPreferredLanguage() != null && !user.getPreferredLanguage().isBlank())
                        ? user.getPreferredLanguage()
                        : "en");
        response.put("emailGoalNotifications", user.isEmailGoalNotifications());

        if (user.getRole() == Role.ADMIN) {
            user.setLastLoginAt(java.time.OffsetDateTime.now());
            userRepository.save(user);
        }

        publishWelcomeIfEligible(user);

        return response;
    }

    public User currentUser(String email) {
        return userRepository.findByEmail(email).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
    }

    public UserResponse profile(String email) {
        return toUserResponse(currentUser(email));
    }

    public UserResponse toUserResponse(User user) {
        if (organizationEmployeeRepository != null) {
            Optional<OrganizationEmployee> orgAssoc = organizationEmployeeRepository.findByUserIdWithOrganization(user.getId());
            if (orgAssoc.isPresent()) {
                return UserResponse.from(
                        user,
                        orgAssoc.get().getOrganization().getId(),
                        orgAssoc.get().getOrganization().getOrganizationName());
            }
        }
        return UserResponse.from(user);
    }

    public UserResponse updateProfile(String authenticatedEmail, ProfileUpdateRequest request) {
        User user = currentUser(authenticatedEmail);
        if (userRepository.existsByEmailAndIdNot(request.email(), user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }

        user.setName(request.name());
        user.setEmail(request.email());
        user.setCity(request.city());
        user.setCountry(request.country());
        user.setPreferredTransportationMode(request.preferredTransportationMode());
        user.setPreferredDietType(request.preferredDietType());
        user.setHouseholdSize(request.householdSize());
        user.setSustainabilityGoal(request.sustainabilityGoal());
        user.setTargetCarbonReductionPercentage(request.targetCarbonReductionPercentage());
        User saved = userRepository.save(user);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(authenticatedEmail);
            cacheInvalidationService.evictEmailMapping(request.email());
            cacheInvalidationService.evictUserCaches(saved.getId());
        }

        return toUserResponse(saved);
    }

    public void changePassword(String email, PasswordChangeRequest request) {
        User user = currentUser(email);
        changePassword(user, request);
    }

    public void changePassword(Long userId, PasswordChangeRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Authenticated user not found"));
        changePassword(user, request);
    }

    private void changePassword(User user, PasswordChangeRequest request) {
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New passwords do not match");
        }
        if (user.isMustChangePassword() && request.newPassword().equals(request.currentPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password must be different from your temporary password");
        }
        if (!request.newPassword().matches("^(?=.*[A-Za-z])(?=.*\\d).{8,72}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password must be at least 8 characters and include letters and numbers");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        User savedUser = userRepository.save(user);

        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(savedUser.getEmail());
            cacheInvalidationService.evictUserCaches(savedUser.getId());
        }

        if (notificationService != null) {
            boolean isAdminAccount = savedUser.getRole() == Role.ADMIN;
            notificationService.notifyUser(
                    savedUser,
                    null,
                    isAdminAccount ? "SECURITY" : "ANNOUNCEMENTS",
                    "ACCOUNT_SECURITY",
                    "Password Updated",
                    "Your Carbon Tracker account password was successfully updated.",
                    "notificationsModule.events.passwordUpdated",
                    Map.of(),
                    "USER",
                    savedUser.getId(),
                    isAdminAccount ? "/admin/profile" : "/profile",
                    "pwd_changed_" + savedUser.getId() + "_" + System.currentTimeMillis()
            );
        }

        publishWelcomeIfEligible(savedUser);
    }

    private void publishWelcomeIfEligible(User user) {
        if (eventPublisher != null
                && user != null
                && user.getId() != null
                && user.isActive()
                && user.isWelcomeEmailEligible()
                && !user.isMustChangePassword()
                && "NONE".equals(user.getWelcomeEmailStatus())) {
            eventPublisher.publishEvent(new UserFirstLoginEvent(user.getId()));
        }
    }

    public UserResponse updatePreferences(String email, UserPreferencesRequest request) {
        User user = currentUser(email);
        if (request.preferredLanguage() != null && !request.preferredLanguage().isBlank()) {
            user.setPreferredLanguage(EmailTemplateLocalization.normalizeLanguage(request.preferredLanguage()));
        }
        if (request.emailGoalNotifications() != null) {
            user.setEmailGoalNotifications(request.emailGoalNotifications());
        }
        User saved = userRepository.save(user);
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(saved.getEmail());
            cacheInvalidationService.evictUserCaches(saved.getId());
        }
        return toUserResponse(saved);
    }
}