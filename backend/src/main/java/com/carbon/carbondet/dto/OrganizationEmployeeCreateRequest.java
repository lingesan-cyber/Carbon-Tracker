package com.carbon.carbondet.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OrganizationEmployeeCreateRequest(
        @NotBlank(message = "Employee name is required")
        @Size(max = 100, message = "Employee name cannot exceed 100 characters")
        String name,

        @NotBlank(message = "Employee email is required")
        @Email(message = "Please enter a valid employee email")
        String email,

        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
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
        String country,

        @Size(max = 16)
        String preferredLanguage
) {
    public OrganizationEmployeeCreateRequest(
            String name,
            String email,
            String password,
            String department,
            String jobTitle,
            String employeeCode,
            String city,
            String country) {
        this(name, email, password, department, jobTitle, employeeCode, city, country, "en");
    }
}
