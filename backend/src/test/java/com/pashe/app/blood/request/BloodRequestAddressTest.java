package com.pashe.app.blood.request;

import java.time.OffsetDateTime;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BloodRequestAddressTest {
    @Test
    void acceptsOptionalAddressAndRejectsOverlongAddress() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var deadline = OffsetDateTime.now().plusDays(1);
            var withoutAddress = new BloodRequestCreateRequest(
                    "O+", 1, "Test Hospital", "URGENT", deadline, 23.8, 90.4);
            assertNull(withoutAddress.hospitalAddress());
            assertTrue(validator.validate(withoutAddress).isEmpty());
            var withAddress = new BloodRequestCreateRequest(
                    "O+", 1, "Test Hospital", "URGENT", deadline, 23.8, 90.4,
                    "Road 5, Building B, Floor 3, Ward 2");
            assertTrue(validator.validate(withAddress).isEmpty());
            var tooLong = new BloodRequestCreateRequest(
                    "O+", 1, "Test Hospital", "URGENT", deadline, 23.8, 90.4,
                    "x".repeat(501));
            assertTrue(validator.validate(tooLong).stream().anyMatch(
                    violation -> violation.getPropertyPath().toString().equals("hospitalAddress")));
        }
    }
}
