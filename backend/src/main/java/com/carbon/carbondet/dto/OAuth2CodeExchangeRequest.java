package com.carbon.carbondet.dto;

import jakarta.validation.constraints.NotBlank;

public record OAuth2CodeExchangeRequest(
        @NotBlank(message = "Authorization code is required")
        String code
) {}
