package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.CacheInvalidationService;
import com.carbon.carbondet.service.NotificationService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomOAuth2UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private OAuth2User mockOAuth2User;

    private CustomOAuth2UserService customOAuth2UserService;
    private OAuth2UserRequest dummyUserRequest;

    @BeforeEach
    void setUp() {
        customOAuth2UserService = new CustomOAuth2UserService(userRepository, passwordEncoder);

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
                "dummy-token-value",
                Instant.now(),
                Instant.now().plusSeconds(3600)
        );

        dummyUserRequest = new OAuth2UserRequest(clientRegistration, accessToken);
    }

    @Test
    @DisplayName("Should create new active USER when Google user is not in database")
    void shouldCreateNewUserWhenNotExists() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-12345",
                "email", "newuser@gmail.com",
                "email_verified", true,
                "name", "Alex Rivera"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);
        when(userRepository.findByEmail("newuser@gmail.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$randomSecurePasswordHash123");

        User savedUser = new User();
        savedUser.setId(42L);
        savedUser.setName("Alex Rivera");
        savedUser.setEmail("newuser@gmail.com");
        savedUser.setRole(Role.USER);
        savedUser.setActive(true);
        savedUser.setPasswordHash("$2a$10$randomSecurePasswordHash123");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        OAuth2User result = customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User);

        assertThat(result).isInstanceOf(CustomOAuth2User.class);
        CustomOAuth2User customUser = (CustomOAuth2User) result;
        assertThat(customUser.getUser().getId()).isEqualTo(42L);
        assertThat(customUser.getUser().getEmail()).isEqualTo("newuser@gmail.com");
        assertThat(customUser.getUser().getRole()).isEqualTo(Role.USER);
        assertThat(customUser.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User persisted = captor.getValue();
        assertThat(persisted.getName()).isEqualTo("Alex Rivera");
        assertThat(persisted.getEmail()).isEqualTo("newuser@gmail.com");
        assertThat(persisted.getRole()).isEqualTo(Role.USER);
        assertThat(persisted.isActive()).isTrue();
        assertThat(persisted.getPasswordHash()).isEqualTo("$2a$10$randomSecurePasswordHash123");
    }

    @Test
    @DisplayName("Should allow existing user to log in and preserve their existing password and role (ADMIN)")
    void shouldPreserveExistingUserRoleAndPassword() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-99999",
                "email", "admin@carbon.local",
                "email_verified", true,
                "name", "Google Name That Differs"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        User existingAdmin = new User();
        existingAdmin.setId(1L);
        existingAdmin.setName("Original Admin Name");
        existingAdmin.setEmail("admin@carbon.local");
        existingAdmin.setRole(Role.ADMIN);
        existingAdmin.setActive(true);
        existingAdmin.setPasswordHash("$2a$10$existingSecureAdminPasswordHash");

        when(userRepository.findByEmail("admin@carbon.local")).thenReturn(Optional.of(existingAdmin));

        OAuth2User result = customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User);

        assertThat(result).isInstanceOf(CustomOAuth2User.class);
        CustomOAuth2User customUser = (CustomOAuth2User) result;
        assertThat(customUser.getUser().getId()).isEqualTo(1L);
        assertThat(customUser.getUser().getRole()).isEqualTo(Role.ADMIN);
        assertThat(customUser.getUser().getPasswordHash()).isEqualTo("$2a$10$existingSecureAdminPasswordHash");
        assertThat(customUser.getAuthorities()).extracting("authority").containsExactly("ROLE_ADMIN");

        // Verify repository.save is NEVER called for existing user
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("Should prevent duplicate accounts when existing user logs in again via Google")
    void shouldPreventDuplicateAccountsOnSubsequentLogins() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-55555",
                "email", "frequent@gmail.com",
                "email_verified", true,
                "name", "Frequent User"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        User existingUser = new User();
        existingUser.setId(15L);
        existingUser.setName("Frequent User");
        existingUser.setEmail("frequent@gmail.com");
        existingUser.setRole(Role.USER);
        existingUser.setActive(true);
        existingUser.setPasswordHash("$2a$10$existingHash");

        when(userRepository.findByEmail("frequent@gmail.com")).thenReturn(Optional.of(existingUser));

        OAuth2User result = customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User);

        assertThat(result).isInstanceOf(CustomOAuth2User.class);
        assertThat(((CustomOAuth2User) result).getUser().getId()).isEqualTo(15L);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("Should reject Google account when email_verified is false")
    void shouldRejectUnverifiedGoogleEmail() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-000",
                "email", "unverified@gmail.com",
                "email_verified", false,
                "name", "Unverified Person"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        assertThatThrownBy(() -> customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .hasMessageContaining("Google email address is not verified");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("Should reject Google authentication when email attribute is missing")
    void shouldRejectMissingGoogleEmail() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-000",
                "name", "No Email Person"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        assertThatThrownBy(() -> customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .hasMessageContaining("Email not found");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("Should reject login when existing account is deactivated")
    void shouldRejectDeactivatedUserAccount() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-777",
                "email", "disabled@carbon.local",
                "email_verified", true,
                "name", "Disabled User"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        User deactivatedUser = new User();
        deactivatedUser.setId(99L);
        deactivatedUser.setEmail("disabled@carbon.local");
        deactivatedUser.setActive(false);

        when(userRepository.findByEmail("disabled@carbon.local")).thenReturn(Optional.of(deactivatedUser));

        assertThatThrownBy(() -> customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .hasMessageContaining("account is deactivated");

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    @DisplayName("Should link existing mixed-case email/password account without creating duplicate")
    void shouldLinkExistingMixedCasePasswordAccount() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-case-123",
                "email", "MixedCase@Example.com",
                "email_verified", true,
                "name", "Google Name"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        User existingPasswordUser = new User();
        existingPasswordUser.setId(77L);
        existingPasswordUser.setName("Original Password User");
        existingPasswordUser.setEmail("MixedCase@Example.com");
        existingPasswordUser.setRole(Role.USER);
        existingPasswordUser.setActive(true);
        existingPasswordUser.setPasswordHash("$2a$10$originalPasswordHash");

        when(userRepository.findByEmail("mixedcase@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("mixedcase@example.com"))
                .thenReturn(Optional.of(existingPasswordUser));

        OAuth2User result = customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User);

        assertThat(result).isInstanceOf(CustomOAuth2User.class);
        User linked = ((CustomOAuth2User) result).getUser();
        assertThat(linked.getId()).isEqualTo(77L);
        assertThat(linked.getName()).isEqualTo("Original Password User");
        assertThat(linked.getPasswordHash()).isEqualTo("$2a$10$originalPasswordHash");
        verify(userRepository, never()).save(any(User.class));
        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    @DisplayName("Should recover cleanly from concurrent users_email_key duplicate violation without duplicate side effects")
    void shouldRecoverFromConcurrentDuplicateKeyViolation() {
        NotificationService notificationService = mock(NotificationService.class);
        CacheInvalidationService cacheInvalidationService = mock(CacheInvalidationService.class);
        customOAuth2UserService.setNotificationService(notificationService);
        customOAuth2UserService.setCacheInvalidationService(cacheInvalidationService);

        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-race-1",
                "email", "race@example.com",
                "email_verified", true,
                "name", "Race User"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        User winner = new User();
        winner.setId(201L);
        winner.setName("Race User");
        winner.setEmail("race@example.com");
        winner.setRole(Role.USER);
        winner.setActive(true);
        winner.setPasswordHash("$2a$10$winnerHash");

        when(userRepository.findByEmail("race@example.com"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(winner));
        when(userRepository.findByEmailIgnoreCase("race@example.com"))
                .thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$loserHash");

        SQLException sqlEx = new SQLException(
                "ERROR: duplicate key value violates unique constraint \"users_email_key\"", "23505");
        ConstraintViolationException cve = new ConstraintViolationException(
                "could not execute statement", sqlEx, "users_email_key");
        when(userRepository.save(any(User.class)))
                .thenThrow(new DataIntegrityViolationException("Duplicate email", cve));

        OAuth2User result = customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User);

        assertThat(result).isInstanceOf(CustomOAuth2User.class);
        User resolved = ((CustomOAuth2User) result).getUser();
        assertThat(resolved.getId()).isEqualTo(201L);
        assertThat(resolved.getPasswordHash()).isEqualTo("$2a$10$winnerHash");

        // Losing concurrent request must NOT emit duplicate notifications or cache evictions
        verifyNoInteractions(notificationService, cacheInvalidationService);
    }

    @Test
    @DisplayName("Should handle two concurrent threads registering the same Google email idempotently")
    void shouldHandleConcurrentThreadsRegisteringSameEmail() throws Exception {
        AtomicReference<User> storedUser = new AtomicReference<>();
        CountDownLatch bothReadEmpty = new CountDownLatch(2);

        when(userRepository.findByEmail("parallel@example.com")).thenAnswer(inv -> {
            User existing = storedUser.get();
            if (existing == null) {
                bothReadEmpty.countDown();
                bothReadEmpty.await();
            }
            return Optional.ofNullable(existing);
        });
        when(userRepository.findByEmailIgnoreCase("parallel@example.com"))
                .thenAnswer(inv -> Optional.ofNullable(storedUser.get()));
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$parallelHash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User candidate = inv.getArgument(0);
            candidate.setId(301L);
            if (storedUser.compareAndSet(null, candidate)) {
                return candidate;
            }
            SQLException sqlEx = new SQLException(
                    "ERROR: duplicate key value violates unique constraint \"users_email_key\"", "23505");
            throw new DataIntegrityViolationException(
                    "Duplicate email", new ConstraintViolationException("dup", sqlEx, "users_email_key"));
        });

        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-parallel",
                "email", "parallel@example.com",
                "email_verified", true,
                "name", "Parallel User"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<OAuth2User>> futures = pool.invokeAll(List.of(
                    () -> customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User),
                    () -> customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User)
            ));
            User first = ((CustomOAuth2User) futures.get(0).get()).getUser();
            User second = ((CustomOAuth2User) futures.get(1).get()).getUser();
            assertThat(first.getId()).isEqualTo(301L);
            assertThat(second.getId()).isEqualTo(301L);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("Should rethrow unrelated DataIntegrityViolationException instead of swallowing it")
    void shouldRethrowUnrelatedDatabaseIntegrityException() {
        Map<String, Object> attributes = Map.of(
                "sub", "google-sub-err",
                "email", "dberror@example.com",
                "email_verified", true,
                "name", "DB Error User"
        );
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);
        when(userRepository.findByEmail("dberror@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("dberror@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hash");

        SQLException notNullSqlEx = new SQLException(
                "ERROR: null value in column \"name\" violates not-null constraint", "23502");
        DataIntegrityViolationException unrelated = new DataIntegrityViolationException(
                "Not null violation", new ConstraintViolationException("not null", notNullSqlEx, null));
        when(userRepository.save(any(User.class))).thenThrow(unrelated);

        assertThatThrownBy(() -> customOAuth2UserService.processOAuth2User(dummyUserRequest, mockOAuth2User))
                .isSameAs(unrelated);
    }
}
