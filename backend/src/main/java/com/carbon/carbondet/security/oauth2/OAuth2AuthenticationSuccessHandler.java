package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationSuccessHandler.class);

    private final OAuth2AuthorizationCodeService authorizationCodeService;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    @Value("${carbon.oauth2.authorized-redirect-uri:http://localhost:5173/oauth2/redirect}")
    private String defaultRedirectUri = "http://localhost:5173/oauth2/redirect";

    @Value("${carbon.security.allow-ngrok-origins:true}")
    private boolean allowNgrokOrigins = true;

    @Autowired
    public OAuth2AuthenticationSuccessHandler(
            OAuth2AuthorizationCodeService authorizationCodeService,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        this.authorizationCodeService = authorizationCodeService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authorizationRequestRepository = authorizationRequestRepository;
    }

    public OAuth2AuthenticationSuccessHandler(
            OAuth2AuthorizationCodeService authorizationCodeService,
            UserRepository userRepository,
            HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        this(authorizationCodeService, userRepository, new BCryptPasswordEncoder(), authorizationRequestRepository, null);
    }

    public OAuth2AuthenticationSuccessHandler(
            OAuth2AuthorizationCodeService authorizationCodeService,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository,
            String defaultRedirectUri) {
        this.authorizationCodeService = authorizationCodeService;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder != null ? passwordEncoder : new BCryptPasswordEncoder();
        this.authorizationRequestRepository = authorizationRequestRepository;
        this.defaultRedirectUri = (defaultRedirectUri != null && !defaultRedirectUri.isBlank())
                ? defaultRedirectUri
                : "http://localhost:5173/oauth2/redirect";
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        if (response.isCommitted()) {
            log.debug("Response has already been committed. Unable to redirect.");
            return;
        }

        User user = extractUser(authentication);
        if (user == null) {
            log.error("Unable to extract user from OAuth2 authentication: principalClass={}",
                    authentication.getPrincipal() != null ? authentication.getPrincipal().getClass().getName() : "null");
            String redirectUri = resolveRedirectUri(request);
String errorUrl = UriComponentsBuilder.fromUriString(redirectUri)
        .queryParam("error", "Authentication failed")
        .build()
        .encode()
        .toUriString();

response.sendRedirect(errorUrl);
            return;
        }

        // Generate short-lived (60s) single-use authorization code stored in Redis
        String code = authorizationCodeService.createAuthorizationCode(user.getId());

        // Welcome email UserFirstLoginEvent is published once inside OAuth2AuthorizationCodeService.exchangeCode()
        // after the single-use authorization code is consumed and the session exchange succeeds.

        // Redirect with ONLY the temporary authorization code - never expose JWT or user details in URL
        String redirectUri = resolveRedirectUri(request);

String targetUrl = UriComponentsBuilder.fromUriString(redirectUri)
        .queryParam("code", code)
        .encode()
        .build()
        .toUriString();

        clearAuthenticationAttributes(request, response);
        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }

    protected void clearAuthenticationAttributes(HttpServletRequest request, HttpServletResponse response) {
        super.clearAuthenticationAttributes(request);
        authorizationRequestRepository.removeAuthorizationRequestCookies(request, response);
    }

    private User extractUser(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        log.debug("Extracting user from authentication principal type: {}",
                principal != null ? principal.getClass().getName() : "null");

        if (principal instanceof CustomOAuth2User customOAuth2User) {
            return customOAuth2User.getUser();
        }

        if (principal instanceof OAuth2User oAuth2User) {
            Map<String, Object> attributes = oAuth2User.getAttributes();
            String email = extractEmail(oAuth2User);
            if (email != null && !email.isBlank()) {
                final String normalizedEmail = email.toLowerCase().trim();
                Optional<User> existingUser = userRepository.findByEmail(normalizedEmail)
                        .or(() -> userRepository.findByEmailIgnoreCase(normalizedEmail));
                if (existingUser.isPresent()) {
                    User user = existingUser.get();
                    if (!user.isActive()) {
                        log.warn("OAuth2 login rejected: User account is deactivated for email {}", normalizedEmail);
                        return null;
                    }
                    return user;
                }

                // Defensive fallback: If user was not yet created, safely provision the new user
                log.info("Provisioning user via OAuth2 success handler fallback for email: {}", normalizedEmail);
                return provisionFallbackUser(normalizedEmail, attributes);
            } else {
                log.error("No email attribute found in OAuth2 principal attributes. Keys: {}",
                        attributes != null ? attributes.keySet() : "null");
            }
        }

        log.error("Authentication principal is not a supported OAuth2User: {}",
                principal != null ? principal.getClass().getName() : "null");
        return null;
    }

    private String extractEmail(OAuth2User oAuth2User) {
        if (oAuth2User instanceof OidcUser oidcUser) {
            String email = oidcUser.getEmail();
            if (email != null && !email.isBlank()) {
                return email;
            }
        }
        Map<String, Object> attributes = oAuth2User.getAttributes();
        if (attributes != null && attributes.get("email") != null) {
            return String.valueOf(attributes.get("email"));
        }
        return null;
    }

    private User provisionFallbackUser(String email, Map<String, Object> attributes) {
        if (attributes == null) {
            log.error("Cannot provision user without attributes");
            return null;
        }

        Object emailVerifiedObj = attributes.get("email_verified");
        boolean isEmailVerified = Boolean.TRUE.equals(emailVerifiedObj)
                || "true".equalsIgnoreCase(String.valueOf(emailVerifiedObj));

        if (!isEmailVerified) {
            log.warn("OAuth2 fallback provisioning rejected: Google email is not verified for {}", email);
            return null;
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

        User newUser = new User();
        newUser.setName(name);
        newUser.setEmail(email);
        newUser.setRole(Role.USER);
        newUser.setActive(true);
        newUser.setWelcomeEmailEligible(true);
        String rawPassword = UUID.randomUUID().toString();
        newUser.setPasswordHash(passwordEncoder != null
                ? passwordEncoder.encode(rawPassword)
                : new BCryptPasswordEncoder().encode(rawPassword));

        try {
            User saved = userRepository.saveAndFlush(newUser);
            log.info("New user registered via OAuth2 fallback: id={}, email={}", saved.getId(), saved.getEmail());
            return saved;
        } catch (DataIntegrityViolationException ex) {
            if (!CustomOAuth2UserService.isUsersEmailUniqueViolation(ex)) {
                throw ex;
            }
            User existing = userRepository.findByEmail(email)
                    .or(() -> userRepository.findByEmailIgnoreCase(email))
                    .orElseThrow(() -> ex);
            if (!existing.isActive()) {
                log.warn("Concurrent OAuth2 fallback login rejected: User account is deactivated for email {}", email);
                return null;
            }
            log.info("Concurrent OAuth2 fallback login resolved to existing user: id={}, email={}",
                    existing.getId(), existing.getEmail());
            return existing;
        }
    }
    private String resolveRedirectUri(HttpServletRequest request) {
        String resolved = OAuth2RedirectResolver.resolve(
                request, "/oauth2/redirect", defaultRedirectUri, allowNgrokOrigins);
        log.info("OAuth2 success redirect resolved: {}", resolved);
        return resolved;
    }
}
