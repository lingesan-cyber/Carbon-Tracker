package com.carbon.carbondet.security;

import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Date;

@Service
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private static final long DEFAULT_EXPIRATION_MS = 86_400_000L; // 24 hours
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey signingKey;
    private final long expirationMs;

    @Autowired
    public JwtService(
            @Value("${carbon.jwt.secret:${JWT_SECRET:}}") String configuredSecret,
            @Value("${carbon.jwt.expiration-ms:${JWT_EXPIRATION_MS:86400000}}") long expirationMs,
            Environment environment) {
        boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));
        String effectiveSecret = configuredSecret != null ? configuredSecret.trim() : "";

        if (isProd) {
            if (effectiveSecret.isEmpty()) {
                throw new IllegalStateException(
                        "JWT_SECRET (carbon.jwt.secret) must be set when running with the 'prod' profile.");
            }
            if (effectiveSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
                throw new IllegalStateException(
                        "JWT_SECRET (carbon.jwt.secret) must be at least 32 bytes (256 bits) in production.");
            }
            this.signingKey = Keys.hmacShaKeyFor(effectiveSecret.getBytes(StandardCharsets.UTF_8));
        } else if (effectiveSecret.isEmpty()) {
            this.signingKey = generateEphemeralKey();
            log.warn("No JWT_SECRET (carbon.jwt.secret) is configured for non-production profile; "
                    + "using an ephemeral randomly generated signing key. "
                    + "Existing JWT tokens will be invalidated after application restart. "
                    + "Set JWT_SECRET (at least 32 bytes) to persist tokens across restarts.");
        } else if (effectiveSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT_SECRET (carbon.jwt.secret) must be at least 32 bytes (256 bits).");
        } else {
            this.signingKey = Keys.hmacShaKeyFor(effectiveSecret.getBytes(StandardCharsets.UTF_8));
        }

        this.expirationMs = expirationMs > 0 ? expirationMs : DEFAULT_EXPIRATION_MS;
    }

    private static SecretKey generateEphemeralKey() {
        byte[] keyBytes = new byte[MIN_SECRET_BYTES];
        new SecureRandom().nextBytes(keyBytes);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private SecretKey getSigningKey() {
        return signingKey;
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    // Generate JWT token
    public String generateToken(String email) {
        return generateToken(email, null);
    }

    public String generateToken(String email, Long userId) {
        var builder = Jwts.builder()
                .subject(email)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs));
        if (userId != null) {
            builder.claim("userId", userId);
        }
        return builder.signWith(getSigningKey()).compact();
    }

    // Extract email from token
    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    // Validate token
    public boolean isTokenValid(String token, String email) {
        try {
            String tokenEmail = extractEmail(token);
            return tokenEmail.equals(email);
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    public Long extractUserId(String token) {
        Object value = parseClaims(token).get("userId");
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public boolean isTokenValid(String token, User user) {
        try {
            Claims claims = parseClaims(token);
            Object userIdClaim = claims.get("userId");
            Long tokenUserId = null;
            if (userIdClaim instanceof Number number) {
                tokenUserId = number.longValue();
            } else if (userIdClaim instanceof String text) {
                try {
                    tokenUserId = Long.valueOf(text);
                } catch (NumberFormatException ignored) {
                    tokenUserId = null;
                }
            }
            return tokenUserId != null
                    ? tokenUserId.equals(user.getId())
                    : user.getEmail().equals(claims.getSubject());
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    public String generateOrganizationToken(String email, Long organizationId) {
        var builder = Jwts.builder()
                .subject(email)
                .claim("accountType", "ORGANIZATION")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs));
        if (organizationId != null) {
            builder.claim("orgId", organizationId);
        }
        return builder.signWith(getSigningKey()).compact();
    }

    public String extractAccountType(String token) {
        Object value = parseClaims(token).get("accountType");
        return value != null ? String.valueOf(value) : null;
    }

    public Long extractOrganizationId(String token) {
        Object value = parseClaims(token).get("orgId");
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public boolean isOrganizationTokenValid(String token, Organization organization) {
        try {
            Claims claims = parseClaims(token);
            if (!"ORGANIZATION".equals(String.valueOf(claims.get("accountType")))) {
                return false;
            }
            Object orgIdClaim = claims.get("orgId");
            Long orgId = null;
            if (orgIdClaim instanceof Number number) {
                orgId = number.longValue();
            } else if (orgIdClaim instanceof String text) {
                try {
                    orgId = Long.valueOf(text);
                } catch (NumberFormatException ignored) {
                    orgId = null;
                }
            }
            return orgId != null
                    ? orgId.equals(organization.getId())
                    : organization.getEmail().equalsIgnoreCase(claims.getSubject());
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }
}
