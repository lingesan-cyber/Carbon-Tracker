package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.AbstractIntegrationTest;
import com.carbon.carbondet.dto.LoginRequest;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import com.carbon.carbondet.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
class GoogleOAuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private CustomOAuth2UserService customOAuth2UserService;

    @Autowired
    private CustomOidcUserService customOidcUserService;

    @Autowired
    private OAuth2AuthenticationSuccessHandler successHandler;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private OAuth2AuthorizationCodeService oAuth2AuthorizationCodeService;

    @Autowired
    private AuthService authService;

    private OAuth2UserRequest createDummyUserRequest() {
        ClientRegistration clientRegistration = ClientRegistration.withRegistrationId("google")
                .clientId("test-google-client-id")
                .clientSecret("test-google-client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .build();

        OAuth2AccessToken token = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "dummy-token",
                Instant.now(),
                Instant.now().plusSeconds(3600)
        );

        return new OAuth2UserRequest(clientRegistration, token);
    }

    @Test
    @DisplayName("End-to-end: First-time Google user is registered in PostgreSQL with valid JWT and USER role")
    void testNewGoogleUserRegistrationAndJwtGeneration() throws Exception {
        String googleEmail = "newecouser@gmail.com";
        assertThat(userRepository.findByEmail(googleEmail)).isEmpty();

        Map<String, Object> attributes = Map.of(
                "sub", "sub-google-101",
                "email", googleEmail,
                "email_verified", true,
                "name", "New Eco Champion"
        );

        OAuth2User rawUser = new DefaultOAuth2User(List.of(), attributes, "sub");
        OAuth2User processed = customOAuth2UserService.processOAuth2User(createDummyUserRequest(), rawUser);

        assertThat(processed).isInstanceOf(CustomOAuth2User.class);
        CustomOAuth2User customOAuth2User = (CustomOAuth2User) processed;
        User user = customOAuth2User.getUser();

        // Verify database persistence
        Optional<User> persisted = userRepository.findByEmail(googleEmail);
        assertThat(persisted).isPresent();
        assertThat(persisted.get().getName()).isEqualTo("New Eco Champion");
        assertThat(persisted.get().getRole()).isEqualTo(Role.USER);
        assertThat(persisted.get().isActive()).isTrue();
        assertThat(persisted.get().getPasswordHash()).isNotBlank();

        // Verify JWT generation
        String jwtToken = jwtService.generateToken(user.getEmail(), user.getId());
        assertThat(jwtToken).isNotBlank();
        assertThat(jwtService.extractEmail(jwtToken)).isEqualTo(googleEmail);
        assertThat(jwtService.extractUserId(jwtToken)).isEqualTo(user.getId());
        assertThat(jwtService.isTokenValid(jwtToken, user)).isTrue();

        // Verify Success Handler generates redirect with temporary code only
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication auth = new UsernamePasswordAuthenticationToken(customOAuth2User, null, customOAuth2User.getAuthorities());
        successHandler.onAuthenticationSuccess(request, response, auth);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isNotNull();
        assertThat(redirectUrl).startsWith("http://localhost:5173/oauth2/redirect?code=");
        assertThat(redirectUrl).doesNotContain("token=");
        assertThat(redirectUrl).doesNotContain("email=");
        assertThat(redirectUrl).doesNotContain("role=");

        // Extract code from redirect URL
        String code = redirectUrl.substring(redirectUrl.indexOf("code=") + 5);
        assertThat(code).isNotBlank();

        // Exchange code for JWT session
        Map<String, Object> exchangeResult = oAuth2AuthorizationCodeService.exchangeCode(code);
        assertThat(exchangeResult.get("token")).isNotNull();
        assertThat(exchangeResult.get("email")).isEqualTo(googleEmail);
        assertThat(exchangeResult.get("role")).isEqualTo("USER");
        assertThat(exchangeResult.get("id")).isEqualTo(user.getId());

        // Verify single-use: Reusing the same code must fail with 401 Unauthorized
        assertThatThrownBy(() -> oAuth2AuthorizationCodeService.exchangeCode(code))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Invalid, expired, or already used authorization code");
    }

    @Test
    @DisplayName("End-to-end: Existing ADMIN logging in via Google preserves ADMIN role and original password")
    void testExistingAdminGoogleLoginPreservesPasswordAndRole() {
        String adminEmail = "integrationadmin@carbon.local";
        String originalPasswordPlain = "AdminSuperSecret2026!";

        User admin = new User();
        admin.setName("Master Administrator");
        admin.setEmail(adminEmail);
        admin.setRole(Role.ADMIN);
        admin.setActive(true);
        admin.setPasswordHash(passwordEncoder.encode(originalPasswordPlain));
        admin = userRepository.save(admin);

        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-admin-555",
                "email", adminEmail,
                "email_verified", true,
                "name", "Different Name From Google"
        );

        OAuth2User rawUser = new DefaultOAuth2User(List.of(), attributes, "sub");
        OAuth2User processed = customOAuth2UserService.processOAuth2User(createDummyUserRequest(), rawUser);

        CustomOAuth2User customOAuth2User = (CustomOAuth2User) processed;
        User resultUser = customOAuth2User.getUser();

        assertThat(resultUser.getId()).isEqualTo(admin.getId());
        assertThat(resultUser.getRole()).isEqualTo(Role.ADMIN);
        assertThat(passwordEncoder.matches(originalPasswordPlain, resultUser.getPasswordHash())).isTrue();

        // Also verify existing password login continues working seamlessly
        Map<String, Object> loginResponse = authService.login(new LoginRequest(adminEmail, originalPasswordPlain));
        assertThat(loginResponse.get("token")).isNotNull();
        assertThat(loginResponse.get("role")).isEqualTo(Role.ADMIN);
    }

    @Test
    @DisplayName("End-to-end: OIDC flow creates CustomOidcUser, handles SuccessHandler redirect and exchange")
    void testOidcFlowCreatesCustomOidcUserAndSuccessHandlerExchange() throws Exception {
        String oidcEmail = "oidcecouser@gmail.com";
        assertThat(userRepository.findByEmail(oidcEmail)).isEmpty();

        Map<String, Object> claims = Map.of(
                "sub", "sub-oidc-999",
                "email", oidcEmail,
                "email_verified", true,
                "name", "OIDC Eco User"
        );

        org.springframework.security.oauth2.core.oidc.OidcIdToken idToken =
                new org.springframework.security.oauth2.core.oidc.OidcIdToken("token-str", Instant.now(), Instant.now().plusSeconds(3600), claims);
        org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser rawOidcUser =
                new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(List.of(), idToken, "sub");

        ClientRegistration clientReg = ClientRegistration.withRegistrationId("google")
                .clientId("test-client")
                .clientSecret("test-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .build();
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "tok", Instant.now(), Instant.now().plusSeconds(3600));
        org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest oidcReq =
                new org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest(clientReg, token, idToken);

        org.springframework.security.oauth2.core.oidc.user.OidcUser processed = customOidcUserService.processOidcUser(oidcReq, rawOidcUser);
        assertThat(processed).isInstanceOf(CustomOidcUser.class);
        CustomOidcUser customOidcUser = (CustomOidcUser) processed;
        assertThat(customOidcUser.getUser().getEmail()).isEqualTo(oidcEmail);
        assertThat(customOidcUser.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");

        // Verify Success Handler redirect with code
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication auth = new UsernamePasswordAuthenticationToken(customOidcUser, null, customOidcUser.getAuthorities());
        successHandler.onAuthenticationSuccess(request, response, auth);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isNotNull();
        assertThat(redirectUrl).startsWith("http://localhost:5173/oauth2/redirect?code=");
        String code = redirectUrl.substring(redirectUrl.indexOf("code=") + 5);

        Map<String, Object> exchangeResult = oAuth2AuthorizationCodeService.exchangeCode(code);
        assertThat(exchangeResult.get("token")).isNotNull();
        assertThat(exchangeResult.get("email")).isEqualTo(oidcEmail);
        assertThat(exchangeResult.get("role")).isEqualTo("USER");
    }

    @Test
    @DisplayName("End-to-end: Fallback in SuccessHandler provisions new user if raw OIDC principal arrives")
    void testRawOidcUserFallbackInSuccessHandler() throws Exception {
        String fallbackEmail = "fallbackoidc@gmail.com";
        assertThat(userRepository.findByEmail(fallbackEmail)).isEmpty();

        Map<String, Object> claims = Map.of(
                "sub", "sub-fallback-111",
                "email", fallbackEmail,
                "email_verified", true,
                "name", "Fallback User"
        );

        org.springframework.security.oauth2.core.oidc.OidcIdToken idToken =
                new org.springframework.security.oauth2.core.oidc.OidcIdToken("token-str", Instant.now(), Instant.now().plusSeconds(3600), claims);
        org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser rawOidcUser =
                new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(List.of(), idToken, "sub");

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication auth = new UsernamePasswordAuthenticationToken(rawOidcUser, null, List.of());

        successHandler.onAuthenticationSuccess(request, response, auth);

        String redirectUrl = response.getRedirectedUrl();
        assertThat(redirectUrl).isNotNull();
        assertThat(redirectUrl).startsWith("http://localhost:5173/oauth2/redirect?code=");
        String code = redirectUrl.substring(redirectUrl.indexOf("code=") + 5);

        // Verify user was provisioned in PostgreSQL
        Optional<User> provisioned = userRepository.findByEmail(fallbackEmail);
        assertThat(provisioned).isPresent();
        assertThat(provisioned.get().getRole()).isEqualTo(Role.USER);
        assertThat(provisioned.get().isActive()).isTrue();

        // Code exchange must work seamlessly
        Map<String, Object> exchangeResult = oAuth2AuthorizationCodeService.exchangeCode(code);
        assertThat(exchangeResult.get("email")).isEqualTo(fallbackEmail);
    }
}
