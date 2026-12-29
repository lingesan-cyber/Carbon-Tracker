package com.carbon.carbondet.dto;

import jakarta.validation.constraints.NotBlank;

public record OrganizationDeactivateRequest(
        @NotBlank(message = "Current password is required to deactivate the organization account")
        String currentPassword
) {}
