package com.carbon.carbondet.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrganizationProfileUpdateRequest(
        @NotBlank(message = "Organization name is required")
        @Size(min = 2, max = 150, message = "Organization name must be between 2 and 150 characters")
        String organizationName,

        @Email(message = "Please enter a valid contact email")
        @Size(max = 255, message = "Contact email must not exceed 255 characters")
        String contactEmail,

        @Size(max = 40, message = "Contact phone must not exceed 40 characters")
        String contactPhone,

        @Size(max = 255, message = "Website URL must not exceed 255 characters")
        String website,

        @Size(max = 255, message = "Address must not exceed 255 characters")
        String address,

        @Size(max = 100, message = "Industry must not exceed 100 characters")
        String industry
) {}
