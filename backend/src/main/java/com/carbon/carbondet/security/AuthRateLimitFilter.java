package com.carbon.carbondet.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight bounded per-IP fixed-window rate limiter protecting authentication
 * and AI recommendation generation endpoints against brute force and quota exhaustion.
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private final boolean enabled;
    private final int authMaxRequestsPerMinute;
    private final int aiMaxRequestsPerMinute;

    private final Cache<String, AtomicInteger> authBuckets = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(10_000)
            .build();

    private final Cache<String, AtomicInteger> aiBuckets = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(1))
            .maximumSize(10_000)
            .build();

    public AuthRateLimitFilter(
            @Value("${carbon.rate-limit.enabled:true}") boolean enabled,
            @Value("${carbon.rate-limit.auth-requests-per-minute:30}") int authMaxRequestsPerMinute,
            @Value("${carbon.rate-limit.ai-requests-per-minute:15}") int aiMaxRequestsPerMinute) {
        this.enabled = enabled;
        this.authMaxRequestsPerMinute = Math.max(1, authMaxRequestsPerMinute);
        this.aiMaxRequestsPerMinute = Math.max(1, aiMaxRequestsPerMinute);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled || !"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !isAuthPath(path) && !isAiGeneratePath(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        String clientKey = resolveClientIp(request) + ":" + (isAuthPath(path) ? "auth" : "ai");

        Cache<String, AtomicInteger> cache = isAuthPath(path) ? authBuckets : aiBuckets;
        int limit = isAuthPath(path) ? authMaxRequestsPerMinute : aiMaxRequestsPerMinute;

        AtomicInteger counter = cache.get(clientKey, k -> new AtomicInteger(0));
        if (counter.incrementAndGet() > limit) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"status\":429,\"message\":\"Too many requests. Please wait a minute and try again.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isAuthPath(String path) {
        return path.equals("/api/auth/login")
                || path.equals("/api/auth/register")
                || path.equals("/api/auth/forgot-password")
                || path.equals("/api/auth/verify-otp")
                || path.equals("/api/auth/reset-password")
                || path.equals("/api/auth/oauth2/exchange")
                || path.equals("/api/org/auth/login")
                || path.equals("/api/org/auth/register")
                || path.equals("/api/org/auth/forgot-password")
                || path.equals("/api/org/auth/verify-otp")
                || path.equals("/api/org/auth/reset-password");
    }

    private boolean isAiGeneratePath(String path) {
        return path.equals("/api/recommendations/generate")
                || path.equals("/api/user/recommendations/generate");
    }

    private String resolveClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr != null ? remoteAddr : "unknown";
    }
}
