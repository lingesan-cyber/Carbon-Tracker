package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OAuth2HandlerTest {

    @Mock
    private OAuth2AuthorizationCodeService authorizationCodeService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private HttpCookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;

    @Test
    @DisplayName("Success handler generates single-use code and redirects to frontend with code only")
    void successHandlerGeneratesCodeAndRedirects() throws Exception {
        OAuth2AuthenticationSuccessHandler successHandler =
                new OAuth2AuthenticationSuccessHandler(authorizationCodeService, userRepository, authorizationRequestRepository);

        User user = new User();
        user.setId(7L);
        user.setName("Jane Doe");
        user.setEmail("jane@example.com");
        user.setRole(Role.USER);

        CustomOAuth2User customOAuth2User = new CustomOAuth2User(user, Map.of("sub", "sub-123"));
        Authentication authentication = new UsernamePasswordAuthenticationToken(customOAuth2User, null, customOAuth2User.getAuthorities());

        when(authorizationCodeService.createAuthorizationCode(7L)).thenReturn("mocked-auth-code-12345");

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        successHandler.onAuthenticationSuccess(request, response, authentication);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isNotNull();
        assertThat(redirectUrl).isEqualTo("http://localhost:5173/oauth2/redirect?code=mocked-auth-code-12345");
        assertThat(redirectUrl).doesNotContain("token=");
        assertThat(redirectUrl).doesNotContain("email=");
        assertThat(redirectUrl).doesNotContain("role=");
        assertThat(redirectUrl).doesNotContain("id=");

        verify(authorizationRequestRepository).removeAuthorizationRequestCookies(request, response);
    }

    @Test
    @DisplayName("Success handler handles raw OidcUser for existing database user")
    void successHandlerHandlesRawOidcUserForExistingUser() throws Exception {
        OAuth2AuthenticationSuccessHandler successHandler =
                new OAuth2AuthenticationSuccessHandler(authorizationCodeService, userRepository, authorizationRequestRepository);

        User existingUser = new User();
        existingUser.setId(88L);
        existingUser.setEmail("oidcexisting@example.com");
        existingUser.setRole(Role.USER);
        existingUser.setActive(true);

        when(userRepository.findByEmail("oidcexisting@example.com")).thenReturn(Optional.of(existingUser));
        when(authorizationCodeService.createAuthorizationCode(88L)).thenReturn("code-for-88");

        org.springframework.security.oauth2.core.oidc.OidcIdToken idToken =
                new org.springframework.security.oauth2.core.oidc.OidcIdToken(
                        "tok", java.time.Instant.now(), java.time.Instant.now().plusSeconds(3600),
                        Map.of("sub", "sub-88", "email", "oidcexisting@example.com")
                );
        org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser oidcUser =
                new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(java.util.List.of(), idToken, "sub");

        Authentication authentication = new UsernamePasswordAuthenticationToken(oidcUser, null, java.util.List.of());

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        successHandler.onAuthenticationSuccess(request, response, authentication);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isEqualTo("http://localhost:5173/oauth2/redirect?code=code-for-88");
    }

    @Test
    @DisplayName("Success handler rejects deactivated account and redirects to error")
    void successHandlerRejectsDeactivatedAccount() throws Exception {
        OAuth2AuthenticationSuccessHandler successHandler =
                new OAuth2AuthenticationSuccessHandler(authorizationCodeService, userRepository, authorizationRequestRepository);

        User deactivated = new User();
        deactivated.setId(99L);
        deactivated.setEmail("disabled@example.com");
        deactivated.setActive(false);

        when(userRepository.findByEmail("disabled@example.com")).thenReturn(Optional.of(deactivated));

        org.springframework.security.oauth2.core.oidc.OidcIdToken idToken =
                new org.springframework.security.oauth2.core.oidc.OidcIdToken(
                        "tok", java.time.Instant.now(), java.time.Instant.now().plusSeconds(3600),
                        Map.of("sub", "sub-99", "email", "disabled@example.com")
                );
        org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser oidcUser =
                new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(java.util.List.of(), idToken, "sub");

        Authentication authentication = new UsernamePasswordAuthenticationToken(oidcUser, null, java.util.List.of());

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        successHandler.onAuthenticationSuccess(request, response, authentication);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isNotNull();
        assertThat(redirectUrl).startsWith("http://localhost:5173/oauth2/redirect?error=");
        assertThat(java.net.URLDecoder.decode(redirectUrl, java.nio.charset.StandardCharsets.UTF_8))
                .contains("error=Authentication failed");
        verify(authorizationCodeService, never()).createAuthorizationCode(anyLong());
    }

    @Test
    @DisplayName("Failure handler redirects to login page with encoded error parameter")
    void failureHandlerRedirectsWithErrorMessage() throws Exception {
        OAuth2AuthenticationFailureHandler failureHandler =
                new OAuth2AuthenticationFailureHandler(authorizationRequestRepository);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthenticationException exception =
                new OAuth2AuthenticationException(new OAuth2Error("access_denied"), "User cancelled the sign in process");

        failureHandler.onAuthenticationFailure(request, response, exception);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isNotNull();
        assertThat(redirectUrl).startsWith("http://localhost:5173/login?error=");
        assertThat(redirectUrl).contains("cancelled");

        verify(authorizationRequestRepository).removeAuthorizationRequestCookies(request, response);
    }

    @Test
    @DisplayName("Cookie repository saves, restores, and removes authorization requests")
    void cookieRepositoryLifecycle() {
        HttpCookieOAuth2AuthorizationRequestRepository repository =
                new HttpCookieOAuth2AuthorizationRequestRepository();

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        OAuth2AuthorizationRequest authRequest = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("test-client-id")
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .state("state-secret-123")
                .build();

        // Save to response cookie
        repository.saveAuthorizationRequest(authRequest, request, response);
        var cookie = response.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();

        // Restore from request cookie
        request.setCookies(cookie);
        OAuth2AuthorizationRequest restored = repository.loadAuthorizationRequest(request);
        assertThat(restored).isNotNull();
        assertThat(restored.getClientId()).isEqualTo("test-client-id");
        assertThat(restored.getState()).isEqualTo("state-secret-123");

        // Remove cookie
        MockHttpServletResponse removeResponse = new MockHttpServletResponse();
        OAuth2AuthorizationRequest removed = repository.removeAuthorizationRequest(request, removeResponse);
        assertThat(removed).isNotNull();
        assertThat(removed.getState()).isEqualTo("state-secret-123");

        var deletedCookie = removeResponse.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        assertThat(deletedCookie).isNotNull();
        assertThat(deletedCookie.getMaxAge()).isZero();
    }

    @Test
    @DisplayName("Success and failure handlers resolve dynamic ngrok HTTPS hosts and reject untrusted hosts")
    void handlersResolveNgrokHostsSafely() throws Exception {
        OAuth2AuthenticationSuccessHandler successHandler =
                new OAuth2AuthenticationSuccessHandler(authorizationCodeService, userRepository, authorizationRequestRepository);
        OAuth2AuthenticationFailureHandler failureHandler =
                new OAuth2AuthenticationFailureHandler(authorizationRequestRepository);

        User user = new User();
        user.setId(42L);
        user.setName("Ngrok User");
        user.setEmail("ngrok@example.com");
        user.setRole(Role.USER);
        CustomOAuth2User principal = new CustomOAuth2User(user, Map.of("sub", "sub-42"));
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        when(authorizationCodeService.createAuthorizationCode(42L)).thenReturn("ngrok-code-42");

        // Any valid ngrok-free.dev domain
        MockHttpServletRequest ngrokDevReq = new MockHttpServletRequest();
        ngrokDevReq.addHeader("X-Forwarded-Host", "fresh-tunnel-123.ngrok-free.dev");
        ngrokDevReq.addHeader("X-Forwarded-Proto", "https");
        MockHttpServletResponse ngrokDevRes = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(ngrokDevReq, ngrokDevRes, auth);
        assertThat(ngrokDevRes.getRedirectedUrl())
                .isEqualTo("https://fresh-tunnel-123.ngrok-free.dev/oauth2/redirect?code=ngrok-code-42");

        // Failure handler redirects back to ngrok host (not localhost)
        MockHttpServletRequest failReq = new MockHttpServletRequest();
        failReq.addHeader("X-Forwarded-Host", "fresh-tunnel-123.ngrok-free.app");
        failReq.addHeader("X-Forwarded-Proto", "https");
        MockHttpServletResponse failRes = new MockHttpServletResponse();
        failureHandler.onAuthenticationFailure(
                failReq,
                failRes,
                new OAuth2AuthenticationException(new OAuth2Error("access_denied"), "Cancelled"));
        assertThat(failRes.getRedirectedUrl())
                .startsWith("https://fresh-tunnel-123.ngrok-free.app/login?error=");

        // Untrusted host must fall back to defaultRedirectUri (open-redirect protection)
        MockHttpServletRequest evilReq = new MockHttpServletRequest();
        evilReq.addHeader("X-Forwarded-Host", "evil.example.com");
        evilReq.setServerName("evil.example.com");
        MockHttpServletResponse evilRes = new MockHttpServletResponse();
        successHandler.onAuthenticationSuccess(evilReq, evilRes, auth);
        assertThat(evilRes.getRedirectedUrl())
                .isEqualTo("http://localhost:5173/oauth2/redirect?code=ngrok-code-42");
    }

    @Test
    @DisplayName("OAuth2 cookie sets Secure flag when forwarded over HTTPS ngrok tunnel")
    void cookieSetsSecureFlagOverHttps() {
        HttpCookieOAuth2AuthorizationRequestRepository repository =
                new HttpCookieOAuth2AuthorizationRequestRepository();

        MockHttpServletRequest httpsReq = new MockHttpServletRequest();
        httpsReq.addHeader("X-Forwarded-Proto", "https");
        MockHttpServletResponse httpsRes = new MockHttpServletResponse();

        OAuth2AuthorizationRequest authRequest = OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .clientId("test-client-id")
                .redirectUri("https://fresh-tunnel-123.ngrok-free.dev/login/oauth2/code/google")
                .state("state-https")
                .build();

        repository.saveAuthorizationRequest(authRequest, httpsReq, httpsRes);
        var cookie = httpsRes.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        assertThat(cookie).isNotNull();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.isHttpOnly()).isTrue();
    }

    @Test
    @DisplayName("Cookie repository round-trips real Google OAuth2AuthorizationRequest with scopes, nonce, and PKCE over HTTPS")
    void cookieRepositoryRoundTripsRealGoogleAuthorizationRequestWithPkceAndNonce() {
        ClientRegistration google = ClientRegistration.withRegistrationId("google")
                .clientId("test-google-client-id")
                .clientSecret("test-google-client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                .clientName("Google")
                .build();

        DefaultOAuth2AuthorizationRequestResolver resolver =
                new DefaultOAuth2AuthorizationRequestResolver(
                        new InMemoryClientRegistrationRepository(google),
                        "/oauth2/authorization");

        MockHttpServletRequest initRequest = new MockHttpServletRequest("GET", "/oauth2/authorization/google");
        initRequest.setScheme("https");
        initRequest.setServerName("carbon-tracker-0h7i.onrender.com");
        initRequest.setServerPort(443);
        initRequest.setServletPath("/oauth2/authorization/google");
        initRequest.addHeader("X-Forwarded-Proto", "https");

        OAuth2AuthorizationRequest original = resolver.resolve(initRequest);
        assertThat(original).isNotNull();
        assertThat(original.getScopes()).containsExactlyInAnyOrder("openid", "profile", "email");
        assertThat(original.getAdditionalParameters()).containsKeys("nonce", "code_challenge", "code_challenge_method");
        assertThat(original.getAttributes()).containsKeys("registration_id", "nonce", "code_verifier");

        HttpCookieOAuth2AuthorizationRequestRepository repository =
                new HttpCookieOAuth2AuthorizationRequestRepository();

        // Simulate initiation behind Render HTTPS proxy
        MockHttpServletResponse initResponse = new MockHttpServletResponse();
        repository.saveAuthorizationRequest(original, initRequest, initResponse);

        var cookie = initResponse.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        assertThat(cookie).isNotNull();
        assertThat(cookie.getPath()).isEqualTo("/");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.getMaxAge()).isEqualTo(180);
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
        assertThat(cookie.getValue()).doesNotContain("=");
        assertThat(cookie.getValue().length()).isLessThan(4000);

        // Simulate Google callback request returning the cookie over HTTPS
        MockHttpServletRequest callbackRequest = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        callbackRequest.setScheme("https");
        callbackRequest.setServerName("carbon-tracker-0h7i.onrender.com");
        callbackRequest.setServerPort(443);
        callbackRequest.setServletPath("/login/oauth2/code/google");
        callbackRequest.addHeader("X-Forwarded-Proto", "https");
        callbackRequest.setCookies(cookie);

        OAuth2AuthorizationRequest restored = repository.loadAuthorizationRequest(callbackRequest);
        assertThat(restored).isNotNull();
        assertThat(restored.getState()).isEqualTo(original.getState());
        assertThat(restored.getClientId()).isEqualTo(original.getClientId());
        assertThat(restored.getRedirectUri()).isEqualTo("https://carbon-tracker-0h7i.onrender.com/login/oauth2/code/google");
        assertThat(restored.getScopes()).containsExactlyInAnyOrder("openid", "profile", "email");
        assertThat(restored.getAdditionalParameters()).isEqualTo(original.getAdditionalParameters());
        assertThat(restored.getAttributes()).isEqualTo(original.getAttributes());

        // Remove on callback completion preserves matching cookie attributes for browser deletion
        MockHttpServletResponse callbackResponse = new MockHttpServletResponse();
        OAuth2AuthorizationRequest removed = repository.removeAuthorizationRequest(callbackRequest, callbackResponse);
        assertThat(removed).isNotNull();
        assertThat(removed.getState()).isEqualTo(original.getState());

        var deletedCookie = callbackResponse.getCookie(HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        assertThat(deletedCookie).isNotNull();
        assertThat(deletedCookie.getMaxAge()).isZero();
        assertThat(deletedCookie.getPath()).isEqualTo("/");
        assertThat(deletedCookie.isHttpOnly()).isTrue();
        assertThat(deletedCookie.getSecure()).isTrue();
        assertThat(deletedCookie.getAttribute("SameSite")).isEqualTo("Lax");
    }

    @Test
    @DisplayName("Cookie deserialization still rejects disallowed classes and corrupted values")
    void cookieDeserializationRejectsDisallowedAndCorruptedPayloads() {
        String disallowedPayload = CookieUtils.serialize(new ArrayList<>(java.util.List.of("unexpected")));
        var disallowedCookie = new jakarta.servlet.http.Cookie(
                HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                disallowedPayload);
        assertThat(CookieUtils.deserialize(disallowedCookie, Object.class)).isNull();

        var corruptedCookie = new jakarta.servlet.http.Cookie(
                HttpCookieOAuth2AuthorizationRequestRepository.OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME,
                "not-valid-base64-serialized-data");
        assertThat(CookieUtils.deserialize(corruptedCookie, OAuth2AuthorizationRequest.class)).isNull();

        var missingCookieRequest = new MockHttpServletRequest();
        HttpCookieOAuth2AuthorizationRequestRepository repository =
                new HttpCookieOAuth2AuthorizationRequestRepository();
        assertThat(repository.loadAuthorizationRequest(missingCookieRequest)).isNull();
    }
}
