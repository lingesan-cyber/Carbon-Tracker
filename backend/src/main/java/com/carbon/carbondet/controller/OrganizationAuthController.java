package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.service.OrganizationAuthService;
import com.carbon.carbondet.service.OrganizationPasswordResetService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/org/auth")
public class OrganizationAuthController {

    private final OrganizationAuthService organizationAuthService;
    private final OrganizationPasswordResetService passwordResetService;

    public OrganizationAuthController(
            OrganizationAuthService organizationAuthService,
            OrganizationPasswordResetService passwordResetService) {
        this.organizationAuthService = organizationAuthService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping(value = "/register", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public OrganizationResponse register(
            @RequestPart("application") @Valid OrganizationVerificationRegisterRequest application,
            @RequestPart(value = "registrationCertificate", required = false) MultipartFile registrationCertificate,
            @RequestPart(value = "taxDocument", required = false) MultipartFile taxDocument,
            @RequestPart(value = "addressProof", required = false) MultipartFile addressProof,
            @RequestPart(value = "supportingDocuments", required = false) List<MultipartFile> supportingDocuments) {
        return organizationAuthService.registerWithVerification(
                application,
                registrationCertificate,
                taxDocument,
                addressProof,
                supportingDocuments
        );
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody OrganizationLoginRequest request) {
        return ResponseEntity.ok(organizationAuthService.login(request));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('ORGANIZATION')")
    public OrganizationResponse me(Authentication authentication) {
        return organizationAuthService.getCurrentOrganizationResponse(authentication.getName());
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
}
