package com.carbon.carbondet.dto;

public record VerifyOtpResponse(
        boolean success,
        String message,
        String resetToken
) {}
