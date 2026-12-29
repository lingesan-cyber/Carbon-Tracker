package com.carbon.carbondet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminProfileUpdateRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 100, message = "Full name must be between 2 and 100 characters")
        String name,

        @Size(max = 40, message = "Phone number must not exceed 40 characters")
        @Pattern(
                regexp = "^$|^[0-9+\\-()\\s]{6,25}$",
                message = "Please enter a valid phone number"
        )
        String phone
) {
}
