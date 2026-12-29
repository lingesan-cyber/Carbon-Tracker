package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomOidcUserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private CustomOAuth2UserService customOAuth2UserService;
    private CustomOidcUserService customOidcUserService;
    private OidcUserRequest dummyOidcUserRequest;

    @BeforeEach
    void setUp() {
        customOAuth2UserService = new CustomOAuth2UserService(userRepository, passwordEncoder);
        customOidcUserService = new CustomOidcUserService(customOAuth2UserService);

        ClientRegistration clientRegistration = ClientRegistration.withRegistrationId("google")
                .clientId("dummy-google-client-id")
                .clientSecret("dummy-google-client-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8080/login/oauth2/code/google")
                .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                .tokenUri("https://oauth2.googleapis.com/token")
                .userInfoUri("https://openidconnect.googleapis.com/v1/userinfo")
                .userNameAttributeName("sub")
                .build();

        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "dummy-access-token",
                Instant.now(),
                Instant.now().plusSeconds(3600)
        );

        OidcIdToken idToken = new OidcIdToken(
                "dummy-id-token",
                Instant.now(),
                Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-12345", "email", "oidcuser@gmail.com")
        );

        dummyOidcUserRequest = new OidcUserRequest(clientRegistration, accessToken, idToken);
    }

    @Test
    @DisplayName("Should process OIDC user, create new user in DB, and return CustomOidcUser with ROLE_USER")
    void shouldProcessOidcUserAndCreateNewUser() {
        Map<String, Object> claims = Map.of(
                "sub", "sub-12345",
                "email", "oidcuser@gmail.com",
                "email_verified", true,
                "name", "Google OIDC User"
        );

        OidcIdToken idToken = new OidcIdToken("token-val", Instant.now(), Instant.now().plusSeconds(3600), claims);
        OidcUserInfo userInfo = new OidcUserInfo(claims);
        DefaultOidcUser rawOidcUser = new DefaultOidcUser(Collections.emptyList(), idToken, userInfo, "sub");

        when(userRepository.findByEmail("oidcuser@gmail.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$encodedPasswordHash");

        User savedUser = new User();
        savedUser.setId(50L);
        savedUser.setName("Google OIDC User");
        savedUser.setEmail("oidcuser@gmail.com");
        savedUser.setRole(Role.USER);
        savedUser.setActive(true);
        savedUser.setPasswordHash("$2a$10$encodedPasswordHash");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        OidcUser result = customOidcUserService.processOidcUser(dummyOidcUserRequest, rawOidcUser);

        assertThat(result).isInstanceOf(CustomOidcUser.class);
        CustomOidcUser customOidcUser = (CustomOidcUser) result;
        assertThat(customOidcUser.getUser().getId()).isEqualTo(50L);
        assertThat(customOidcUser.getUser().getEmail()).isEqualTo("oidcuser@gmail.com");
        assertThat(customOidcUser.getUser().getRole()).isEqualTo(Role.USER);
        assertThat(customOidcUser.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
        assertThat(customOidcUser.getIdToken()).isEqualTo(idToken);
        assertThat(customOidcUser.getUserInfo()).isEqualTo(userInfo);

        verify(userRepository).save(any(User.class));
    }

    @Test
    @DisplayName("Should preserve existing user role (ADMIN) when authenticating via OIDC")
    void shouldPreserveExistingAdminRoleThroughOidc() {
        Map<String, Object> claims = Map.of(
                "sub", "sub-admin-99",
                "email", "existingadmin@carbon.local",
                "email_verified", true,
                "name", "Admin Google"
        );

        OidcIdToken idToken = new OidcIdToken("token-val", Instant.now(), Instant.now().plusSeconds(3600), claims);
        DefaultOidcUser rawOidcUser = new DefaultOidcUser(Collections.emptyList(), idToken, "sub");

        User existingAdmin = new User();
        existingAdmin.setId(1L);
        existingAdmin.setName("Super Admin");
        existingAdmin.setEmail("existingadmin@carbon.local");
        existingAdmin.setRole(Role.ADMIN);
        existingAdmin.setActive(true);
        existingAdmin.setPasswordHash("$2a$10$originalAdminPasswordHash");

        when(userRepository.findByEmail("existingadmin@carbon.local")).thenReturn(Optional.of(existingAdmin));

        OidcUser result = customOidcUserService.processOidcUser(dummyOidcUserRequest, rawOidcUser);

        assertThat(result).isInstanceOf(CustomOidcUser.class);
        CustomOidcUser customOidcUser = (CustomOidcUser) result;
        assertThat(customOidcUser.getUser().getId()).isEqualTo(1L);
        assertThat(customOidcUser.getUser().getRole()).isEqualTo(Role.ADMIN);
        assertThat(customOidcUser.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");

        verify(userRepository, never()).save(any(User.class));
    }
}
