package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.event.UserFirstLoginEvent;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

@Service
public class OAuth2AuthorizationCodeService {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthorizationCodeService.class);
    private static final String CODE_KEY_PREFIX = "oauth2:auth_code:";
    private static final Duration CODE_TTL = Duration.ofSeconds(60);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final StringRedisTemplate redisTemplate;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final ApplicationEventPublisher eventPublisher;

    public OAuth2AuthorizationCodeService(
            StringRedisTemplate redisTemplate,
            UserRepository userRepository,
            JwtService jwtService) {
        this(redisTemplate, userRepository, jwtService, null);
    }

    @Autowired
    public OAuth2AuthorizationCodeService(
            StringRedisTemplate redisTemplate,
            UserRepository userRepository,
            JwtService jwtService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher) {
        this.redisTemplate = redisTemplate;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Generates a cryptographically secure, short-lived (60s) authorization code
     * mapped to the authenticated user ID in Redis.
     */
    public String createAuthorizationCode(Long userId) {
        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        String key = CODE_KEY_PREFIX + code;
        try {
            redisTemplate.opsForValue().set(key, String.valueOf(userId), CODE_TTL);
        } catch (Exception e) {
            log.error("Redis unavailable while storing OAuth2 authorization code: {}", e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Authentication service temporarily unavailable");
        }
        log.debug("Created temporary OAuth2 authorization code for userId={}", userId);
        return code;
    }

    /**
     * Atomically consumes the single-use authorization code and returns the JWT
     * and user credentials in the standard login response structure.
     */
    public Map<String, Object> exchangeCode(String code) {
        if (code == null || code.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Authorization code is required");
        }

        String key = CODE_KEY_PREFIX + code.trim();
        String userIdStr;

        try {
            userIdStr = redisTemplate.opsForValue().getAndDelete(key);
        } catch (Exception e) {
            try {
                // Fallback for environments / mock redis that do not implement GETDEL command
                userIdStr = redisTemplate.opsForValue().get(key);
                if (userIdStr != null) {
                    redisTemplate.delete(key);
                }
            } catch (Exception redisEx) {
                log.error("Redis unavailable during OAuth2 code exchange: {}", redisEx.getMessage());
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE, "Authentication service temporarily unavailable");
            }
        }

        if (userIdStr == null || userIdStr.isBlank()) {
            log.warn("OAuth2 code exchange rejected: code is invalid, expired, or already used");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid, expired, or already used authorization code");
        }

        Long userId;
        try {
            userId = Long.valueOf(userIdStr);
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Corrupted authorization code session");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found"));

        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is deactivated");
        }

        String token = jwtService.generateToken(user.getEmail(), user.getId());
        log.info("Successfully exchanged OAuth2 authorization code for user id={}, email={}", user.getId(), user.getEmail());

        if (eventPublisher != null
                && user.getId() != null
                && user.isActive()
                && user.isWelcomeEmailEligible()
                && !user.isMustChangePassword()
                && "NONE".equals(user.getWelcomeEmailStatus())) {
            eventPublisher.publishEvent(new UserFirstLoginEvent(user.getId()));
        }

        return Map.of(
                "message", "Login successful",
                "token", token,
                "id", user.getId(),
                "name", user.getName(),
                "email", user.getEmail(),
                "role", user.getRole().name()
        );
    }
}
