package com.carbon.carbondet.service;

import com.carbon.carbondet.dto.*;
import com.carbon.carbondet.entity.PasswordResetToken;
import com.carbon.carbondet.entity.User;
import com.carbon.carbondet.repository.PasswordResetTokenRepository;
import com.carbon.carbondet.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_OTP_ATTEMPTS = 5;
    private static final int RESET_TOKEN_EXPIRY_MINUTES = 15;

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final CacheInvalidationService cacheInvalidationService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public PasswordResetService(
            UserRepository userRepository,
            PasswordResetTokenRepository resetTokenRepository,
            EmailService emailService,
            PasswordEncoder passwordEncoder,
            @Autowired(required = false) CacheInvalidationService cacheInvalidationService) {
        this.userRepository = userRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.cacheInvalidationService = cacheInvalidationService;
    }

    @Transactional
    public ForgotPasswordResponse requestPasswordReset(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.email());
        Optional<User> userOpt = userRepository.findByEmail(email);

        // Mitigate user enumeration: if user does not exist, return generic success
        if (userOpt.isEmpty()) {
            log.info("Password reset requested for email (processed generically)");
            return new ForgotPasswordResponse(
                    true,
                    "If an account exists with this email, a verification code has been sent.",
                    (long) RESEND_COOLDOWN_SECONDS
            );
        }

        User user = userOpt.get();
        OffsetDateTime now = OffsetDateTime.now();

        // Check for active token and resend cooldown
        List<PasswordResetToken> activeTokens = resetTokenRepository.findActiveTokensByUserId(user.getId());
        if (!activeTokens.isEmpty()) {
            PasswordResetToken latest = activeTokens.get(0);
            if (latest.getResendAvailableAt() != null && latest.getResendAvailableAt().isAfter(now)) {
                long remainingSeconds = Duration.between(now, latest.getResendAvailableAt()).toSeconds();
                if (remainingSeconds > 0) {
                    throw new ResponseStatusException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            "Please wait " + remainingSeconds + " seconds before requesting another verification code."
                    );
                }
            }
        }

        // Invalidate prior unused tokens
        for (PasswordResetToken oldToken : activeTokens) {
            oldToken.setUsed(true);
            oldToken.setUpdatedAt(now);
            resetTokenRepository.save(oldToken);
        }

        // Generate 6-digit OTP using SecureRandom
        int randomCode = 100_000 + secureRandom.nextInt(900_000);
        String rawOtp = String.valueOf(randomCode);

        // Store hashed OTP
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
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

        // Send email via JavaMailSender
        try {
            emailService.sendPasswordResetOtp(user.getEmail(), rawOtp, OTP_EXPIRY_MINUTES);
        } catch (Exception ex) {
            log.error("Failed to send OTP email to {}: {}", user.getEmail(), ex.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to deliver verification email. Please try again later."
            );
        }

        return new ForgotPasswordResponse(
                true,
                "If an account exists with this email, a verification code has been sent.",
                (long) RESEND_COOLDOWN_SECONDS
        );
    }

    @Transactional
    public VerifyOtpResponse verifyOtp(VerifyOtpRequest request) {
        String email = normalizeEmail(request.email());
        String enteredOtp = request.otp().trim();
        OffsetDateTime now = OffsetDateTime.now();

        List<PasswordResetToken> activeTokens = resetTokenRepository.findActiveTokensByEmail(email);
        if (activeTokens.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "No active password reset request found. Please request a new code."
            );
        }

        PasswordResetToken token = activeTokens.get(0);

        if (token.isOtpVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Verification code already used. Please proceed to reset your password or request a new code."
            );
        }

        // Check expiration
        if (now.isAfter(token.getOtpExpiresAt())) {
            token.setUsed(true);
            token.setUpdatedAt(now);
            resetTokenRepository.save(token);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Verification code has expired. Please request a new code."
            );
        }

        // Check attempts limit
        if (token.getOtpAttempts() >= token.getMaxAttempts()) {
            token.setUsed(true);
            token.setUpdatedAt(now);
            resetTokenRepository.save(token);
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Maximum verification attempts exceeded. Please request a new code."
            );
        }

        // Increment attempts
        token.setOtpAttempts(token.getOtpAttempts() + 1);
        token.setUpdatedAt(now);

        // Verify OTP against hashed value
        boolean matches = passwordEncoder.matches(enteredOtp, token.getOtpHash());
        if (!matches) {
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

        // OTP verified successfully: generate cryptographically secure reset token
        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String rawResetToken = HexFormat.of().formatHex(tokenBytes);

        token.setOtpVerified(true);
        token.setResetTokenHash(hashToken(rawResetToken));
        token.setResetTokenExpiresAt(now.plusMinutes(RESET_TOKEN_EXPIRY_MINUTES));
        resetTokenRepository.save(token);

        log.info("OTP verified successfully for user ID: {}", token.getUser().getId());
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

        if (newPassword.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters.");
        }

        List<PasswordResetToken> activeTokens = resetTokenRepository.findActiveTokensByEmail(email);
        if (activeTokens.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid or expired password reset session. Please request a new code."
            );
        }

        PasswordResetToken token = activeTokens.get(0);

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
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid password reset token."
            );
        }

        // Update user password
        User user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        // Consume reset token
        token.setUsed(true);
        token.setUpdatedAt(now);
        resetTokenRepository.save(token);

        // Evict caches
        if (cacheInvalidationService != null) {
            cacheInvalidationService.evictEmailMapping(user.getEmail());
            cacheInvalidationService.evictUserCaches(user.getId());
        }

        log.info("Password successfully reset for user ID: {}", user.getId());
        return new ResetPasswordResponse(true, "Your password has been successfully reset. You may now sign in.");
    }

    private String normalizeEmail(String email) {
        if (email == null) return "";
        return email.trim().toLowerCase();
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
