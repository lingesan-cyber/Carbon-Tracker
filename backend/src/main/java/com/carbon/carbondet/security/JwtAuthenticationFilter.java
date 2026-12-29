package com.carbon.carbondet.security;

import com.carbon.carbondet.enums.OrganizationStatus;
import com.carbon.carbondet.enums.OrganizationVerificationStatus;
import com.carbon.carbondet.repository.OrganizationEmployeeRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import com.carbon.carbondet.repository.UserRepository;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.Set;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final Set<String> PUBLIC_ORG_AUTH_PATHS = Set.of(
            "/api/org/auth/register",
            "/api/org/auth/login",
            "/api/org/auth/forgot-password",
            "/api/org/auth/verify-otp",
            "/api/org/auth/reset-password"
    );
    private static final Set<String> PASSWORD_CHANGE_ALLOWED_PATHS = Set.of(
            "/api/auth/me",
            "/api/users/change-password",
            "/api/auth/change-password"
    );
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationEmployeeRepository organizationEmployeeRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this(jwtService, userRepository, null, null);
    }

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            OrganizationRepository organizationRepository) {
        this(jwtService, userRepository, organizationRepository, null);
    }

    @Autowired
    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            @Autowired(required = false) OrganizationRepository organizationRepository,
            @Autowired(required = false) OrganizationEmployeeRepository organizationEmployeeRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.organizationEmployeeRepository = organizationEmployeeRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        String requestUri = request.getRequestURI();
        return (servletPath != null && PUBLIC_ORG_AUTH_PATHS.contains(servletPath))
                || (requestUri != null && PUBLIC_ORG_AUTH_PATHS.contains(requestUri));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                String email = jwtService.extractEmail(token);
                if (SecurityContextHolder.getContext().getAuthentication() == null) {
                    String accountType = jwtService.extractAccountType(token);
                    if ("ORGANIZATION".equals(accountType)) {
                        if (organizationRepository != null) {
                            Long tokenOrgId = jwtService.extractOrganizationId(token);
                            var org = tokenOrgId == null
                                    ? organizationRepository.findByEmailIgnoreCase(email)
                                    : organizationRepository.findById(tokenOrgId)
                                            .or(() -> organizationRepository.findByEmailIgnoreCase(email));
                            org.filter(candidate -> candidate.getStatus() == OrganizationStatus.ACTIVE
                                            && candidate.getVerificationStatus() == OrganizationVerificationStatus.APPROVED
                                            && jwtService.isOrganizationTokenValid(token, candidate))
                                    .ifPresent(candidate -> {
                                        UsernamePasswordAuthenticationToken authentication =
                                                new UsernamePasswordAuthenticationToken(candidate.getEmail(), null,
                                                        List.of(new SimpleGrantedAuthority("ROLE_ORGANIZATION")));
                                        authentication.setDetails(candidate.getId());
                                        SecurityContextHolder.getContext().setAuthentication(authentication);
                                    });
                        }
                    } else {
                        Long tokenUserId = jwtService.extractUserId(token);
                        var user = tokenUserId == null
                                ? userRepository.findByEmail(email)
                                : userRepository.findById(tokenUserId)
                                        .or(() -> userRepository.findByEmail(email));
                        var matchedUser = user.filter(candidate -> candidate.isActive()
                                        && jwtService.isTokenValid(token, candidate)
                                        && (organizationEmployeeRepository == null
                                                || !organizationEmployeeRepository.hasInactiveOrganizationForUser(candidate.getId())))
                                .orElse(null);

                        if (matchedUser != null) {
                            if (matchedUser.isMustChangePassword() && !isAllowedDuringPasswordChange(request)) {
                                SecurityContextHolder.clearContext();
                                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                                response.setContentType("application/json");
                                response.setCharacterEncoding("UTF-8");
                                response.getWriter().write(
                                        "{\"status\":403,\"code\":\"PASSWORD_CHANGE_REQUIRED\","
                                        + "\"message\":\"Password change required before accessing this resource.\"}");
                                return;
                            }
                            UsernamePasswordAuthenticationToken authentication =
                                    new UsernamePasswordAuthenticationToken(matchedUser.getEmail(), null,
                                            List.of(new SimpleGrantedAuthority("ROLE_" + matchedUser.getRole().name())));
                            authentication.setDetails(matchedUser.getId());
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                        }
                    }
                    if (SecurityContextHolder.getContext().getAuthentication() == null) {
                        log.debug("JWT rejected for authenticated request: subject={}", email);
                    }
                }
            } catch (JwtException | IllegalArgumentException exception) {
                SecurityContextHolder.clearContext();
                log.debug("JWT parsing failed for request {} {}", request.getMethod(), request.getRequestURI());
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAllowedDuringPasswordChange(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        String requestUri = request.getRequestURI();
        return (servletPath != null && PASSWORD_CHANGE_ALLOWED_PATHS.contains(servletPath))
                || (requestUri != null && PASSWORD_CHANGE_ALLOWED_PATHS.contains(requestUri));
    }
}
