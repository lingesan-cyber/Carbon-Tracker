package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.Organization;
import com.carbon.carbondet.entity.OrganizationPasswordResetToken;
import com.carbon.carbondet.repository.OrganizationPasswordResetTokenRepository;
import com.carbon.carbondet.repository.OrganizationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
public class OrganizationPasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationPasswordResetService.class);

    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int RESET_TOKEN_EXPIRY_MINUTES = 15;

    private final OrganizationRepository organizationRepository;
    private final OrganizationPasswordResetTokenRepository resetTokenRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom = new SecureRandom();

    public OrganizationPasswordResetService(
            OrganizationRepository organizationRepository,
            OrganizationPasswordResetTokenRepository resetTokenRepository,
            EmailService emailService,
            PasswordEncoder passwordEncoder) {
        this.organizationRepository = organizationRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public ForgotPasswordResponse requestPasswordReset(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.email());
        Optional<Organization> orgOpt = organizationRepository.findByEmailIgnoreCase(email);

        if (orgOpt.isEmpty()) {
            return new ForgotPasswordResponse(
                    true,
                    "If an organization account exists with this email, a verification code has been sent.",
                    (long) RESEND_COOLDOWN_SECONDS
            );
        }

        Organization org = orgOpt.get();
        OffsetDateTime now = OffsetDateTime.now();

        List<OrganizationPasswordResetToken> activeTokens = resetTokenRepository.findActiveTokensByOrganizationId(org.getId());
        if (!activeTokens.isEmpty()) {
            OrganizationPasswordResetToken latest = activeTokens.get(0);
            if (latest.getResendAvailableAt() != null && latest.getResendAvailableAt().isAfter(now)) {
                long remaining = Duration.between(now, latest.getResendAvailableAt()).toSeconds();
                if (remaining > 0) {
                    throw new ResponseStatusException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "Please wait " + remaining + " seconds before requesting another verification code."
                    );
                }
            }
        }

        for (OrganizationPasswordResetToken oldToken : activeTokens) {
            oldToken.setUsed(true);
            oldToken.setUpdatedAt(now);
            resetTokenRepository.save(oldToken);
        }

        int randomCode = 100_000 + secureRandom.nextInt(900_000);
        String rawOtp = String.valueOf(randomCode);

        OrganizationPasswordResetToken resetToken = new OrganizationPasswordResetToken();
        resetToken.setOrganization(org);
        resetToken.setOtpHash(passwordEncoder.encode(rawOtp));
        resetToken.setOtpExpiresAt(now.plusMinutes(OTP_EXPIRY_MINUTES));
        resetToken.setResendAvailableAt(now.plusSeconds(RESEND_COOLDOWN_SECONDS));
        resetToken.setOtpAttempts(0);
        resetToken.setMaxAttempts(MAX_OTP_ATTEMPTS);
        resetToken.setOtpVerified(false);
        resetToken.setUsed(false);
        resetToken.setCreatedAt(now);
        resetToken.setUpdatedAt(now);
        resetTokenRepository.save(resetToken);

        try {
            emailService.sendPasswordResetOtp(org.getEmail(), rawOtp, OTP_EXPIRY_MINUTES);
        } catch (Exception ex) {
            log.error("Failed to send organization OTP email to {}: {}", org.getEmail(), ex.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to deliver verification email. Please try again later."
            );
        }

        return new ForgotPasswordResponse(
                true,
                "If an organization account exists with this email, a verification code has been sent.",
                (long) RESEND_COOLDOWN_SECONDS
        );
    }

    @Transactional
    public VerifyOtpResponse verifyOtp(VerifyOtpRequest request) {
        String email = normalizeEmail(request.email());
        String enteredOtp = request.otp().trim();
        OffsetDateTime now = OffsetDateTime.now();

        List<OrganizationPasswordResetToken> activeTokens = resetTokenRepository.findActiveTokensByEmail(email);
        if (activeTokens.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No active password reset request found. Please request a new code."
            );
        }

        OrganizationPasswordResetToken token = activeTokens.get(0);

        if (token.isOtpVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Verification code already used. Please proceed to reset your password or request a new code."
            );
        }

        if (now.isAfter(token.getOtpExpiresAt())) {
            token.setUsed(true);
            token.setUpdatedAt(now);
            resetTokenRepository.save(token);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Verification code has expired. Please request a new code."
            );
        }

        if (token.getOtpAttempts() >= token.getMaxAttempts()) {
            token.setUsed(true);
            token.setUpdatedAt(now);
            resetTokenRepository.save(token);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum verification attempts exceeded. Please request a new code."
            );
        }

        token.setOtpAttempts(token.getOtpAttempts() + 1);
        token.setUpdatedAt(now);

        if (!passwordEncoder.matches(enteredOtp, token.getOtpHash())) {
            int remaining = token.getMaxAttempts() - token.getOtpAttempts();
            if (remaining <= 0) {
                token.setUsed(true);
                resetTokenRepository.save(token);
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Maximum verification attempts exceeded. Please request a new code."
                );
            }
            resetTokenRepository.save(token);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid verification code. " + remaining + " attempt(s) remaining."
            );
        }

        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String rawResetToken = HexFormat.of().formatHex(tokenBytes);

        token.setOtpVerified(true);
        token.setResetTokenHash(hashToken(rawResetToken));
        token.setResetTokenExpiresAt(now.plusMinutes(RESET_TOKEN_EXPIRY_MINUTES));
        resetTokenRepository.save(token);

        return new VerifyOtpResponse(true, "Verification code confirmed.", rawResetToken);
    }

    @Transactional
    public ResetPasswordResponse resetPassword(ResetPasswordRequest request) {
        String email = normalizeEmail(request.email());
        String newPassword = request.newPassword();
        String confirmPassword = request.confirmPassword();
        OffsetDateTime now = OffsetDateTime.now();

        if (!newPassword.equals(confirmPassword)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Passwords do not match.");
        }

        if (newPassword.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters.");
        }

        List<OrganizationPasswordResetToken> activeTokens = resetTokenRepository.findActiveTokensByEmail(email);
        if (activeTokens.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid or expired password reset session. Please request a new code."
            );
        }

        OrganizationPasswordResetToken token = activeTokens.get(0);

        if (!token.isOtpVerified() || token.isUsed()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid password reset session. OTP verification is required."
            );
        }

        if (token.getResetTokenExpiresAt() == null || now.isAfter(token.getResetTokenExpiresAt())) {
            token.setUsed(true);
            token.setUpdatedAt(now);
            resetTokenRepository.save(token);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Password reset session has expired. Please request a new code."
            );
        }

        String providedTokenHash = hashToken(request.resetToken().trim());
        if (!MessageDigest.isEqual(
                providedTokenHash.getBytes(StandardCharsets.UTF_8),
                token.getResetTokenHash().getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid password reset token.");
        }

        Organization org = token.getOrganization();
        org.setPasswordHash(passwordEncoder.encode(newPassword));
        organizationRepository.save(org);

        token.setUsed(true);
        token.setUpdatedAt(now);
        resetTokenRepository.save(token);

        return new ResetPasswordResponse(true, "Your organization password has been successfully reset.");
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }
}
