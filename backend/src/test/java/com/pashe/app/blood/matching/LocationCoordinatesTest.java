package com.pashe.app.blood.matching;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;

class LocationCoordinatesTest {
    @Test
    void acceptsValidPairsAndLegacyMissingCoordinates() {
        assertDoesNotThrow(() -> LocationCoordinates.validateOptional(23.7, 90.4));
        assertDoesNotThrow(() -> LocationCoordinates.validateOptional(0.0, 0.0));
        assertDoesNotThrow(() -> LocationCoordinates.validateOptional(null, null));
    }

    @Test
    void rejectsInvalidOrIncompletePairs() {
        assertThrows(ResponseStatusException.class, () -> LocationCoordinates.validateOptional(null, 90.4));
        assertThrows(ResponseStatusException.class, () -> LocationCoordinates.validateOptional(23.7, null));
        assertThrows(ResponseStatusException.class, () -> LocationCoordinates.validateOptional(91.0, 90.4));
        assertThrows(ResponseStatusException.class, () -> LocationCoordinates.validateOptional(23.7, 181.0));
        assertThrows(ResponseStatusException.class, () -> LocationCoordinates.validateOptional(Double.NaN, 90.4));
        assertThrows(ResponseStatusException.class, () -> LocationCoordinates.validateOptional(23.7, Double.POSITIVE_INFINITY));
    }
}
