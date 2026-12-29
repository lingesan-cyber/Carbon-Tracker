package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.PasswordResetToken;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.PasswordResetTokenRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PasswordResetServiceTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordResetTokenRepository resetTokenRepository = mock(PasswordResetTokenRepository.class);
    private final EmailService emailService = mock(EmailService.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final CacheInvalidationService cacheInvalidationService = mock(CacheInvalidationService.class);

    private PasswordResetService passwordResetService;
    private User testUser;

    @BeforeEach
    void setUp() {
        passwordResetService = new PasswordResetService(
                userRepository,
                resetTokenRepository,
                emailService,
                passwordEncoder,
                cacheInvalidationService
        );

        testUser = new User();
        testUser.setId(101L);
        testUser.setEmail("alex.rivera@example.com");
        testUser.setPasswordHash(passwordEncoder.encode("oldPassword123"));
    }

    @Test
    @DisplayName("requestPasswordReset: generates 6-digit OTP, stores hash, sends email")
    void requestPasswordReset_success() {
        when(userRepository.findByEmail("alex.rivera@example.com")).thenReturn(Optional.of(testUser));
        when(resetTokenRepository.findActiveTokensByUserId(101L)).thenReturn(Collections.emptyList());

        ForgotPasswordResponse response = passwordResetService.requestPasswordReset(
                new ForgotPasswordRequest("alex.rivera@example.com")
        );

        assertThat(response.success()).isTrue();
        assertThat(response.cooldownSeconds()).isEqualTo(60L);

        // Verify email was sent with a 6-digit code
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtp(eq("alex.rivera@example.com"), otpCaptor.capture(), eq(5));
        String sentOtp = otpCaptor.getValue();
        assertThat(sentOtp).matches("^\\d{6}$");

        // Verify token entity was saved with hashed OTP
        ArgumentCaptor<PasswordResetToken> tokenCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(resetTokenRepository).save(tokenCaptor.capture());
        PasswordResetToken savedToken = tokenCaptor.getValue();
        assertThat(savedToken.getUser()).isEqualTo(testUser);
        assertThat(passwordEncoder.matches(sentOtp, savedToken.getOtpHash())).isTrue();
        assertThat(savedToken.isUsed()).isFalse();
        assertThat(savedToken.isOtpVerified()).isFalse();
    }

    @Test
    @DisplayName("requestPasswordReset: returns generic response for unregistered email without sending email")
    void requestPasswordReset_unregisteredEmail_returnsGenericSuccess() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        ForgotPasswordResponse response = passwordResetService.requestPasswordReset(
                new ForgotPasswordRequest("unknown@example.com")
        );

        assertThat(response.success()).isTrue();
        assertThat(response.message()).contains("If an account exists with this email");
        verifyNoInteractions(emailService);
        verify(resetTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("requestPasswordReset: rejects request if within 60-second cooldown")
    void requestPasswordReset_cooldownActive_throwsTooManyRequests() {
        when(userRepository.findByEmail("alex.rivera@example.com")).thenReturn(Optional.of(testUser));

        PasswordResetToken active = new PasswordResetToken();
        active.setResendAvailableAt(OffsetDateTime.now().plusSeconds(45));
        when(resetTokenRepository.findActiveTokensByUserId(101L)).thenReturn(List.of(active));

        assertThatThrownBy(() -> passwordResetService.requestPasswordReset(
                new ForgotPasswordRequest("alex.rivera@example.com")))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.TOO_MANY_REQUESTS)
                .hasMessageContaining("seconds before requesting another");

        verifyNoInteractions(emailService);
    }

    @Test
    @DisplayName("verifyOtp: validates correct OTP and returns secure single-use reset token")
    void verifyOtp_success() {
        String rawOtp = "654321";
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setOtpHash(passwordEncoder.encode(rawOtp));
        token.setOtpExpiresAt(OffsetDateTime.now().plusMinutes(5));
        token.setOtpAttempts(0);
        token.setMaxAttempts(5);
        token.setOtpVerified(false);

        when(resetTokenRepository.findActiveTokensByEmail("alex.rivera@example.com"))
                .thenReturn(List.of(token));

        VerifyOtpResponse response = passwordResetService.verifyOtp(
                new VerifyOtpRequest("alex.rivera@example.com", "654321")
        );

        assertThat(response.success()).isTrue();
        assertThat(response.resetToken()).isNotBlank();
        assertThat(token.isOtpVerified()).isTrue();
        assertThat(token.getResetTokenHash()).isNotNull();
        assertThat(token.getResetTokenExpiresAt()).isAfter(OffsetDateTime.now());
    }

    @Test
    @DisplayName("verifyOtp: incorrect OTP increments attempts and reports remaining count")
    void verifyOtp_wrongOtp_incrementsAttempts() {
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setOtpHash(passwordEncoder.encode("111111"));
        token.setOtpExpiresAt(OffsetDateTime.now().plusMinutes(5));
        token.setOtpAttempts(1);
        token.setMaxAttempts(5);

        when(resetTokenRepository.findActiveTokensByEmail("alex.rivera@example.com"))
                .thenReturn(List.of(token));

        assertThatThrownBy(() -> passwordResetService.verifyOtp(
                new VerifyOtpRequest("alex.rivera@example.com", "999999")))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("3 attempt(s) remaining");

        assertThat(token.getOtpAttempts()).isEqualTo(2);
        verify(resetTokenRepository).save(token);
    }

    @Test
    @DisplayName("verifyOtp: locks token after 5 failed attempts")
    void verifyOtp_maxAttemptsExceeded_locksToken() {
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setOtpHash(passwordEncoder.encode("111111"));
        token.setOtpExpiresAt(OffsetDateTime.now().plusMinutes(5));
        token.setOtpAttempts(4);
        token.setMaxAttempts(5);

        when(resetTokenRepository.findActiveTokensByEmail("alex.rivera@example.com"))
                .thenReturn(List.of(token));

        assertThatThrownBy(() -> passwordResetService.verifyOtp(
                new VerifyOtpRequest("alex.rivera@example.com", "999999")))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("Maximum verification attempts exceeded");

        assertThat(token.isUsed()).isTrue();
    }

    @Test
    @DisplayName("verifyOtp: rejects expired OTP")
    void verifyOtp_expiredOtp_throwsBadRequest() {
        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setOtpHash(passwordEncoder.encode("123456"));
        token.setOtpExpiresAt(OffsetDateTime.now().minusMinutes(1)); // Expired

        when(resetTokenRepository.findActiveTokensByEmail("alex.rivera@example.com"))
                .thenReturn(List.of(token));

        assertThatThrownBy(() -> passwordResetService.verifyOtp(
                new VerifyOtpRequest("alex.rivera@example.com", "123456")))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("expired");

        assertThat(token.isUsed()).isTrue();
    }

    @Test
    @DisplayName("resetPassword: valid token updates password hash and marks token used")
    void resetPassword_success() throws Exception {
        String rawToken = "my-secure-reset-token-1234567890123456";
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        String hashedToken = HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setOtpVerified(true);
        token.setUsed(false);
        token.setResetTokenHash(hashedToken);
        token.setResetTokenExpiresAt(OffsetDateTime.now().plusMinutes(10));

        when(resetTokenRepository.findActiveTokensByEmail("alex.rivera@example.com"))
                .thenReturn(List.of(token));

        ResetPasswordResponse response = passwordResetService.resetPassword(
                new ResetPasswordRequest("alex.rivera@example.com", rawToken, "BrandNewPass#99", "BrandNewPass#99")
        );

        assertThat(response.success()).isTrue();
        assertThat(token.isUsed()).isTrue();
        verify(userRepository).save(testUser);
        assertThat(passwordEncoder.matches("BrandNewPass#99", testUser.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches("oldPassword123", testUser.getPasswordHash())).isFalse();
    }

    @Test
    @DisplayName("resetPassword: rejects mismatching password confirmation")
    void resetPassword_mismatchedPasswords_throwsBadRequest() {
        assertThatThrownBy(() -> passwordResetService.resetPassword(
                new ResetPasswordRequest("alex.rivera@example.com", "token", "newPass123", "differentPass456")))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("Passwords do not match");
    }

    @Test
    @DisplayName("resetPassword: rejects invalid or tampered reset token")
    void resetPassword_invalidToken_throwsBadRequest() throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        String realHash = HexFormat.of().formatHex(digest.digest("correct-token".getBytes(StandardCharsets.UTF_8)));

        PasswordResetToken token = new PasswordResetToken();
        token.setUser(testUser);
        token.setOtpVerified(true);
        token.setUsed(false);
        token.setResetTokenHash(realHash);
        token.setResetTokenExpiresAt(OffsetDateTime.now().plusMinutes(10));

        when(resetTokenRepository.findActiveTokensByEmail("alex.rivera@example.com"))
                .thenReturn(List.of(token));

        assertThatThrownBy(() -> passwordResetService.resetPassword(
                new ResetPasswordRequest("alex.rivera@example.com", "tampered-token", "newPass123", "newPass123")))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST)
                .hasMessageContaining("Invalid password reset token");
    }
}
