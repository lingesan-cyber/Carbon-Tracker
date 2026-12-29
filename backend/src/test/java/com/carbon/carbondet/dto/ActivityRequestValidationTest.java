package com.carbon.carbondet.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ActivityRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void rejectsNegativeQuantity() {
        ActivityRequest request = request("-1");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("quantity");
    }

    @Test
    void rejectsZeroQuantityAtApiValidationBoundary() {
        ActivityRequest request = request("0");

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("quantity");
    }

    @Test
    void acceptsSmallestPositiveQuantity() {
        ActivityRequest request = request("0.0001");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void acceptsMaximumQuantityRepresentableByActivityLogColumn() {
        ActivityRequest request = request("9999999999.9999");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void doesNotDefineAnApplicationMaximumForVeryLargeQuantity() {
        ActivityRequest request = request("100000000000000000000");

        assertThat(validator.validate(request)).isEmpty();
    }

    private ActivityRequest request(String quantity) {
        return new ActivityRequest(
                null,
                "TRANSPORTATION",
                "petrol_car",
                new BigDecimal(quantity),
                "km",
                LocalDate.of(2026, 11, 10));
    }
}
