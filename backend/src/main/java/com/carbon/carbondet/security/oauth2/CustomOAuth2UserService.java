package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.CacheInvalidationService;
import com.carbon.carbondet.service.NotificationService;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private static final Logger log = LoggerFactory.getLogger(CustomOAuth2UserService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private NotificationService notificationService;
    private CacheInvalidationService cacheInvalidationService;
    private PlatformTransactionManager transactionManager;

    @Autowired(required = false)
    public void setNotificationService(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Autowired(required = false)
    public void setCacheInvalidationService(CacheInvalidationService cacheInvalidationService) {
        this.cacheInvalidationService = cacheInvalidationService;
    }

    @Autowired(required = false)
    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        this.transactionManager = transactionManager;
    }

    public CustomOAuth2UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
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

        User user = findExistingUser(finalEmail)
                .map(existingUser -> validateAndLogExistingUser(existingUser, "Existing user logged in via Google OAuth2"))
                .orElseGet(() -> createOrResolveConcurrentUser(finalName, finalEmail));

        return new CustomOAuth2User(user, attributes);
    }

    private Optional<User> findExistingUser(String normalizedEmail) {
        return userRepository.findByEmail(normalizedEmail)
                .or(() -> userRepository.findByEmailIgnoreCase(normalizedEmail));
    }

    private Optional<User> findExistingUserInNewTransaction(String normalizedEmail) {
        if (transactionManager == null) {
            return findExistingUser(normalizedEmail);
        }
        TransactionTemplate readTx = new TransactionTemplate(transactionManager);
        readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        readTx.setReadOnly(true);
        return readTx.execute(status -> findExistingUser(normalizedEmail));
    }

    private User validateAndLogExistingUser(User existingUser, String logPrefix) {
        if (!existingUser.isActive()) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("account_disabled"),
                    "Your account is deactivated. Please contact an administrator.");
        }
        // Existing user logged in via Google - preserve existing password, role, and details!
        log.info("{}: id={}, email={}", logPrefix, existingUser.getId(), existingUser.getEmail());
        return existingUser;
    }

    private User createOrResolveConcurrentUser(String name, String email) {
        User newUser = new User();
        newUser.setName(name);
        newUser.setEmail(email);
        newUser.setRole(Role.USER);
        newUser.setActive(true);
        newUser.setWelcomeEmailEligible(true);
        // Secure random BCrypt password hash to satisfy existing NOT NULL constraint
        newUser.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));

        User saved;
        try {
            saved = persistNewUser(newUser);
        } catch (DataIntegrityViolationException ex) {
            if (!isUsersEmailUniqueViolation(ex)) {
                throw ex;
            }
            // Another concurrent request created the account first; reload cleanly after rollback
            User existingUser = findExistingUserInNewTransaction(email)
                    .orElseThrow(() -> ex);
            return validateAndLogExistingUser(
                    existingUser, "Concurrent Google OAuth2 login resolved to existing user");
        }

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
    }

    private User persistNewUser(User newUser) {
        if (transactionManager == null) {
            return userRepository.save(newUser);
        }
        TransactionTemplate insertTx = new TransactionTemplate(transactionManager);
        insertTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return insertTx.execute(status -> userRepository.saveAndFlush(newUser));
    }

    static boolean isUsersEmailUniqueViolation(Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (current != null && depth < 12) {
            if (current instanceof ConstraintViolationException cve) {
                if ("23505".equals(cve.getSQLState())
                        && isUsersEmailConstraint(cve.getConstraintName(), cve.getMessage())) {
                    return true;
                }
            }
            if (current instanceof SQLException sqlEx) {
                if ("23505".equals(sqlEx.getSQLState())
                        && isUsersEmailConstraint(null, sqlEx.getMessage())) {
                    return true;
                }
            }
            current = current.getCause();
            depth++;
        }
        return false;
    }

    private static boolean isUsersEmailConstraint(String constraintName, String message) {
        if (constraintName != null && constraintName.toLowerCase(Locale.ROOT).contains("users_email_key")) {
            return true;
        }
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.contains("users_email_key")
                || (lower.contains("duplicate key") && lower.contains("email"))
                || (lower.contains("unique constraint") && lower.contains("users") && lower.contains("email"));
    }
}
