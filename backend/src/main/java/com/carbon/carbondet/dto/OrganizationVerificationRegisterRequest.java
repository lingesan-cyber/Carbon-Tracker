package com.carbon.carbondet.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrganizationVerificationRegisterRequest(
        @NotBlank(message = "Organization name is required")
        @Size(max = 150, message = "Organization name cannot exceed 150 characters")
        String organizationName,

        @NotBlank(message = "Legal organization name is required")
        @Size(max = 200, message = "Legal organization name cannot exceed 200 characters")
        String legalOrganizationName,

        @NotBlank(message = "Organization type is required")
        @Size(max = 80, message = "Organization type cannot exceed 80 characters")
        String organizationType,

        @NotBlank(message = "Industry / sector is required")
        @Size(max = 100, message = "Industry / sector cannot exceed 100 characters")
        String industry,

        @Size(max = 100, message = "Registration number cannot exceed 100 characters")
        String registrationNumber,

        @Size(max = 100, message = "GSTIN / Tax ID cannot exceed 100 characters")
        String taxId,

        @Size(max = 255, message = "Official website cannot exceed 255 characters")
        String website,

        @NotBlank(message = "Organization size is required")
        @Size(max = 40, message = "Organization size cannot exceed 40 characters")
        String organizationSize,

        @NotBlank(message = "Authorized contact person name is required")
        @Size(max = 150, message = "Contact person name cannot exceed 150 characters")
        String contactPersonName,

        @NotBlank(message = "Designation / job title is required")
        @Size(max = 120, message = "Designation cannot exceed 120 characters")
        String contactPersonDesignation,

        @NotBlank(message = "Official organization email is required")
        @Email(message = "Please enter a valid organization email")
        @Size(max = 255, message = "Organization email cannot exceed 255 characters")
        String email,

        @NotBlank(message = "Mobile number with country code is required")
        @Size(max = 40, message = "Mobile number cannot exceed 40 characters")
        String contactPhone,

        @Size(max = 40, message = "Alternate contact number cannot exceed 40 characters")
        String alternateContactPhone,

        @NotBlank(message = "Country is required")
        @Size(max = 100, message = "Country cannot exceed 100 characters")
        String country,

        @NotBlank(message = "State / province is required")
        @Size(max = 100, message = "State / province cannot exceed 100 characters")
        String stateProvince,

        @NotBlank(message = "City is required")
        @Size(max = 100, message = "City cannot exceed 100 characters")
        String city,

        @NotBlank(message = "Postal code is required")
        @Size(max = 30, message = "Postal code cannot exceed 30 characters")
        String postalCode,

        @NotBlank(message = "Complete office address is required")
        @Size(max = 255, message = "Office address cannot exceed 255 characters")
        String address,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "Confirm password is required")
        String confirmPassword,

        @AssertTrue(message = "You must accept the verification consent before submitting")
        boolean consentAccepted,

        @Size(max = 16)
        String preferredLanguage
) {}
