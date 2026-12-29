package com.carbon.carbondet.dto;

public record ForgotPasswordResponse(
        boolean success,
        String message,
        Long cooldownSeconds
) {}
