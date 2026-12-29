package com.carbon.carbondet.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record OrganizationLoginRequest(
        @NotBlank(message = "Organization email is required")
        @Email(message = "Please enter a valid organization email")
        String email,

        @NotBlank(message = "Password is required")
        String password
) {}
