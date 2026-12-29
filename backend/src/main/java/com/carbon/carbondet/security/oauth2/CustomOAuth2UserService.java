package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.CacheInvalidationService;
import com.carbon.carbondet.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private static final Logger log = LoggerFactory.getLogger(CustomOAuth2UserService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private NotificationService notificationService;
    private CacheInvalidationService cacheInvalidationService;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setCacheInvalidationService(CacheInvalidationService cacheInvalidationService) {
        this.cacheInvalidationService = cacheInvalidationService;
    }

    public CustomOAuth2UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);
        return processOAuth2User(userRequest, oAuth2User);
    }

    public OAuth2User processOAuth2User(OAuth2UserRequest userRequest, OAuth2User oAuth2User) {
        Map<String, Object> attributes = oAuth2User.getAttributes();

        String email = (String) attributes.get("email");
        if (email == null || email.isBlank()) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("missing_email"),
                    "Email not found from Google OAuth provider");
        }
        email = email.toLowerCase().trim();

        Object emailVerifiedObj = attributes.get("email_verified");
        boolean isEmailVerified = Boolean.TRUE.equals(emailVerifiedObj)
                || "true".equalsIgnoreCase(String.valueOf(emailVerifiedObj));

        if (!isEmailVerified) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("unverified_email"),
                    "Google email address is not verified");
        }

        String name = (String) attributes.get("name");
        if (name == null || name.isBlank()) {
            name = (String) attributes.get("given_name");
        }
        if (name == null || name.isBlank()) {
            name = email.split("@")[0];
        }
        if (name.length() > 100) {
            name = name.substring(0, 100);
        }

        final String finalName = name;
        final String finalEmail = email;

        User user = userRepository.findByEmail(finalEmail)
                .map(existingUser -> {
                    if (!existingUser.isActive()) {
                        throw new OAuth2AuthenticationException(
                                new OAuth2Error("account_disabled"),
                                "Your account is deactivated. Please contact an administrator.");
                    }
                    // Existing user logged in via Google - preserve existing password, role, and details!
                    log.info("Existing user logged in via Google OAuth2: id={}, email={}", existingUser.getId(), existingUser.getEmail());
                    return existingUser;
                })
                .orElseGet(() -> {
                    // Create new user for first-time Google login
                    User newUser = new User();
                    newUser.setName(finalName);
                    newUser.setEmail(finalEmail);
                    newUser.setRole(Role.USER);
                    newUser.setActive(true);
                    newUser.setWelcomeEmailEligible(true);
                    // Secure random BCrypt password hash to satisfy existing NOT NULL constraint
                    newUser.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
                    User saved = userRepository.save(newUser);
                    log.info("New user registered via Google OAuth2: id={}, email={}", saved.getId(), saved.getEmail());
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
                                "New Google OAuth User Registered",
                                saved.getName() + " (" + saved.getEmail() + ") joined via Google OAuth2.",
                                "notificationsModule.events.adminUserRegistered",
                                Map.of("name", saved.getName(), "email", saved.getEmail()),
                                "USER",
                                saved.getId(),
                                "/admin/users",
                                "admin_user_reg_" + saved.getId()
                        );
                    }
                    return saved;
                });

        return new CustomOAuth2User(user, attributes);
    }
}
