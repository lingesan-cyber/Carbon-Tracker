package com.carbon.carbondet;

import com.carbon.carbondet.controller.AuthController;
import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.PasswordResetToken;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.enums.Role;
import com.carbon.carbondet.repository.PasswordResetTokenRepository;
import com.carbon.carbondet.repository.UserRepository;
import com.carbon.carbondet.service.AuthService;
import com.carbon.carbondet.service.EmailService;
import com.carbon.carbondet.service.PasswordResetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@SpringBootTest
class PasswordResetIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AuthController authController;

    @Autowired
    private AuthService authService;

    @Autowired
    private PasswordResetService passwordResetService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetTokenRepository resetTokenRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailService emailService;

    private User testUser;
    private final String userEmail = "integration.test.user@example.com";
    private final String initialPassword = "InitialPassword#1";

    @BeforeEach
    void setUp() {
        resetTokenRepository.deleteAll();
        userRepository.findByEmail(userEmail).ifPresent(userRepository::delete);

        User user = new User();
        user.setName("Integration User");
        user.setEmail(userEmail);
        user.setPasswordHash(passwordEncoder.encode(initialPassword));
        user.setRole(Role.USER);
        testUser = userRepository.save(user);
    }

    @Test
    @DisplayName("Complete Forgot Password -> OTP -> Reset -> Login with new password verification")
    void testCompletePasswordResetFlow() {
        // Step 1: Request OTP
        ForgotPasswordRequest forgotReq = new ForgotPasswordRequest(userEmail);
        ResponseEntity<ForgotPasswordResponse> forgotRes = authController.forgotPassword(forgotReq);

        assertThat(forgotRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(forgotRes.getBody()).isNotNull();
        assertThat(forgotRes.getBody().success()).isTrue();

        // Capture OTP sent by EmailService mock
        ArgumentCaptor<String> otpCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetOtp(eq(userEmail), otpCaptor.capture(), anyInt());
        String capturedOtp = otpCaptor.getValue();
        assertThat(capturedOtp).matches("^\\d{6}$");

        // Verify token saved in DB with hashed OTP
        List<PasswordResetToken> tokens = resetTokenRepository.findActiveTokensByEmail(userEmail);
        assertThat(tokens).hasSize(1);
        PasswordResetToken savedToken = tokens.get(0);
        assertThat(savedToken.isOtpVerified()).isFalse();
        assertThat(savedToken.isUsed()).isFalse();

        // Step 2: Verify wrong OTP
        VerifyOtpRequest wrongOtpReq = new VerifyOtpRequest(userEmail, "000000");
        assertThatThrownBy(() -> authController.verifyOtp(wrongOtpReq))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);

        // Step 3: Verify correct OTP
        VerifyOtpRequest correctOtpReq = new VerifyOtpRequest(userEmail, capturedOtp);
        ResponseEntity<VerifyOtpResponse> verifyRes = authController.verifyOtp(correctOtpReq);

        assertThat(verifyRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(verifyRes.getBody()).isNotNull();
        assertThat(verifyRes.getBody().success()).isTrue();
        String resetToken = verifyRes.getBody().resetToken();
        assertThat(resetToken).isNotBlank();

        // Step 4: Reset password with new password
        String newPassword = "UpdatedSecurePassword#99";
        ResetPasswordRequest resetReq = new ResetPasswordRequest(
                userEmail, resetToken, newPassword, newPassword);

        ResponseEntity<ResetPasswordResponse> resetRes = authController.resetPassword(resetReq);

        assertThat(resetRes.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resetRes.getBody()).isNotNull();
        assertThat(resetRes.getBody().success()).isTrue();

        // Step 5: Verify old password fails to login
        LoginRequest oldLoginReq = new LoginRequest(userEmail, initialPassword);
        assertThatThrownBy(() -> authService.login(oldLoginReq))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.UNAUTHORIZED);

        // Step 6: Verify new password succeeds and returns JWT token
        LoginRequest newLoginReq = new LoginRequest(userEmail, newPassword);
        Map<String, Object> loginRes = authService.login(newLoginReq);
        assertThat(loginRes).isNotNull();
        assertThat(loginRes.get("token")).isNotNull();

        // Step 7: Verify reset token cannot be reused (single-use protection)
        assertThatThrownBy(() -> authController.resetPassword(resetReq))
                .isInstanceOf(ResponseStatusException.class)
                .hasFieldOrPropertyWithValue("status", HttpStatus.BAD_REQUEST);
    }
}
