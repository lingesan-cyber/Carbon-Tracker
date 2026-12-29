package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.PasswordChangeRequest;
import com.carbon.carbondet.dto.ProfileUpdateRequest;
import com.carbon.carbondet.dto.UserResponse;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceProfileTest {

    private static final String EMAIL = "user@example.com";

    @Mock
    private UserRepository userRepository;
    @Mock
    private JwtService jwtService;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;
    private User user;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new AuthService(userRepository, passwordEncoder, jwtService);
        user = new User();
        user.setId(1L);
        user.setName("Original Name");
        user.setEmail(EMAIL);
        user.setPasswordHash(passwordEncoder.encode("CurrentPassword1"));
        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void fetchesAuthenticatedUsersProfileWithoutSensitiveFields() {
        UserResponse response = authService.profile(EMAIL);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.email()).isEqualTo(EMAIL);
        assertThat(response.role()).isEqualTo("USER");
        assertThat(response.organizationId()).isNull();
        assertThat(response.organizationName()).isNull();
        assertThat(response).hasNoNullFieldsOrPropertiesExcept(
                "city", "country", "preferredTransportationMode", "preferredDietType",
                "householdSize", "sustainabilityGoal", "targetCarbonReductionPercentage",
                "organizationId", "organizationName");
    }

    @Test
    void updatesProfileAndSustainabilityPreferencesForAuthenticatedUser() {
        ProfileUpdateRequest request = new ProfileUpdateRequest(
                "Updated Name",
                "updated@example.com",
                "Chennai",
                "India",
                "Public transit",
                "Vegetarian",
                4,
                "Reduce transport emissions",
                new BigDecimal("35.50"));
        when(userRepository.existsByEmailAndIdNot("updated@example.com", 1L)).thenReturn(false);

        UserResponse response = authService.updateProfile(EMAIL, request);

        assertThat(response.name()).isEqualTo("Updated Name");
        assertThat(response.email()).isEqualTo("updated@example.com");
        assertThat(user.getCity()).isEqualTo("Chennai");
        assertThat(user.getPreferredTransportationMode()).isEqualTo("Public transit");
        assertThat(user.getPreferredDietType()).isEqualTo("Vegetarian");
        assertThat(user.getHouseholdSize()).isEqualTo(4);
        assertThat(user.getSustainabilityGoal()).isEqualTo("Reduce transport emissions");
        assertThat(user.getTargetCarbonReductionPercentage()).isEqualByComparingTo("35.50");
        verify(userRepository).save(user);
    }

    @Test
    void rejectsDuplicateEmailWithoutChangingProfile() {
        ProfileUpdateRequest request = new ProfileUpdateRequest(
                "Updated Name", "taken@example.com", null, null, null, null, null, null, null);
        when(userRepository.existsByEmailAndIdNot("taken@example.com", 1L)).thenReturn(true);

        assertThatThrownBy(() -> authService.updateProfile(EMAIL, request))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.CONFLICT);
        assertThat(user.getEmail()).isEqualTo(EMAIL);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void changesPasswordWithBcryptAndNeverReturnsHash() {
        authService.changePassword(EMAIL,
                new PasswordChangeRequest("CurrentPassword1", "NewPassword1", "NewPassword1"));

        assertThat(passwordEncoder.matches("NewPassword1", user.getPasswordHash())).isTrue();
        assertThat(user.getPasswordHash()).isNotEqualTo("NewPassword1");
        verify(userRepository).save(user);
    }

    @Test
    void changesPasswordUsingAuthenticatedUserId() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        authService.changePassword(1L,
                new PasswordChangeRequest("CurrentPassword1", "NewPassword1", "NewPassword1"));

        assertThat(passwordEncoder.matches("NewPassword1", user.getPasswordHash())).isTrue();
        verify(userRepository).save(user);
    }

    @Test
    void rejectsIncorrectCurrentPassword() {
        assertThatThrownBy(() -> authService.changePassword(EMAIL,
                new PasswordChangeRequest("wrong", "NewPassword1", "NewPassword1")))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void rejectsPasswordConfirmationMismatch() {
        assertThatThrownBy(() -> authService.changePassword(EMAIL,
                new PasswordChangeRequest("CurrentPassword1", "NewPassword1", "Different1")))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(exception -> ((ResponseStatusException) exception).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(userRepository, never()).save(any(User.class));
    }
}
