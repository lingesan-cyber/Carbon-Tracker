package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.security.oauth2.OAuth2AuthorizationCodeService;
import com.carbon.carbondet.service.AuthService;
import com.carbon.carbondet.service.PasswordResetService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final OAuth2AuthorizationCodeService oAuth2AuthorizationCodeService;

    public AuthController(
            AuthService authService,
            PasswordResetService passwordResetService,
            OAuth2AuthorizationCodeService oAuth2AuthorizationCodeService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
        this.oAuth2AuthorizationCodeService = oAuth2AuthorizationCodeService;
    }

    @PostMapping("/login")
public ResponseEntity<?> login(
        @Valid @RequestBody LoginRequest request) {

    return ResponseEntity.ok(authService.login(request));
}
    @PostMapping("/register")
    public ResponseEntity<?> register(
            @Valid @RequestBody RegisterRequest request) {

        User user = authService.register(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(
            Map.of(
                "message", "Registration successful",
                "id", user.getId(),
                "name", user.getName(),
                "email", user.getEmail(),
                "role", user.getRole()
            )
        );
    }

    @GetMapping("/me")
    public UserResponse profile(Authentication authentication) {
        return authService.toUserResponse(authService.currentUser(authentication.getName()));
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeInitialPassword(
            Authentication authentication,
            @Valid @RequestBody PasswordChangeRequest request) {
        if (authentication == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        authService.changePassword(authentication.getName(), request);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ForgotPasswordResponse> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(passwordResetService.requestPasswordReset(request));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<VerifyOtpResponse> verifyOtp(
            @Valid @RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(passwordResetService.verifyOtp(request));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ResetPasswordResponse> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(passwordResetService.resetPassword(request));
    }

    @PostMapping("/oauth2/exchange")
    public ResponseEntity<?> exchangeOAuth2Code(
            @Valid @RequestBody OAuth2CodeExchangeRequest request) {
        return ResponseEntity.ok(oAuth2AuthorizationCodeService.exchangeCode(request.code()));
    }
}