package com.carbon.carbondet.security.oauth2;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;

@Component
public class OAuth2AuthenticationFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private static final Logger log = LoggerFactory.getLogger(OAuth2AuthenticationFailureHandler.class);

    private final HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    @Value("${carbon.oauth2.failure-redirect-uri:http://localhost:5173/login}")
    private String failureRedirectUri = "http://localhost:5173/login";

    @Value("${carbon.security.allow-ngrok-origins:true}")
    private boolean allowNgrokOrigins = true;

    @Autowired
    public OAuth2AuthenticationFailureHandler(HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository) {
        this.authorizationRequestRepository = authorizationRequestRepository;
    }

    public OAuth2AuthenticationFailureHandler(
            HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository,
            String failureRedirectUri) {
        this.authorizationRequestRepository = authorizationRequestRepository;
        this.failureRedirectUri = (failureRedirectUri != null && !failureRedirectUri.isBlank())
                ? failureRedirectUri
                : "http://localhost:5173/login";
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        log.warn("OAuth2 authentication failed: message={}, exceptionClass={}",
                exception.getMessage(), exception.getClass().getName(), exception);

        String redirectBase = OAuth2RedirectResolver.resolve(
                request, "/login", failureRedirectUri, allowNgrokOrigins);
        String targetUrl = UriComponentsBuilder.fromUriString(redirectBase)
                .queryParam("error", exception.getLocalizedMessage() != null ? exception.getLocalizedMessage() : "Google sign-in failed")
                .encode()
                .build().toUriString();

        authorizationRequestRepository.removeAuthorizationRequestCookies(request, response);
        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }
}
