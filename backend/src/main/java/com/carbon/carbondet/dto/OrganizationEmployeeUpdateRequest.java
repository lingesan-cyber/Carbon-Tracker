package com.carbon.carbondet.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrganizationEmployeeUpdateRequest(
        @NotBlank(message = "Employee name is required")
        @Size(max = 100, message = "Employee name cannot exceed 100 characters")
        String name,

        @NotBlank(message = "Employee email is required")
        @Email(message = "Please enter a valid employee email")
        String email,

        @Size(max = 72, message = "Password cannot exceed 72 characters")
        String password,

        @Size(max = 100)
        String department,

        @Size(max = 100)
        String jobTitle,

        @Size(max = 60)
        String employeeCode,

        @Size(max = 100)
        String city,

        @Size(max = 100)
        String country
) {}
