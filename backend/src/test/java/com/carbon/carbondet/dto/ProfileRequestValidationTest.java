package com.carbon.carbondet.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileRequestValidationTest {
    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void rejectsInvalidProfileFields() {
        ProfileUpdateRequest request = new ProfileUpdateRequest(
                "", "not-an-email", null, null, null, null, 0, null, new BigDecimal("100.01"));

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("name", "email", "householdSize", "targetCarbonReductionPercentage");
    }

    @Test
    void rejectsPasswordsShorterThanExistingRegistrationRequirement() {
        PasswordChangeRequest request = new PasswordChangeRequest("current", "short", "short");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("newPassword");
    }
}
