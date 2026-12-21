
package com.pashe.app.ambulance.booking;

import com.pashe.app.ambulance.booking.service.BookingDistanceCalculator;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class BookingDistanceCalculatorTest {

    private BigDecimal number(String value) {
        return new BigDecimal(value);
    }

    @Test
    void sameLocationHasZeroDistance() {

        BigDecimal distance =
                BookingDistanceCalculator.distanceKm(
                        number("23.7461"),
                        number("90.3742"),
                        number("23.7461"),
                        number("90.3742")
                );

        assertEquals(
                0.0,
                distance.doubleValue(),
                0.000001
        );
    }

    @Test
    void oneDegreeLatitudeIsApproximately111Km() {

        BigDecimal distance =
                BookingDistanceCalculator.distanceKm(
                        number("0"),
                        number("0"),
                        number("1"),
                        number("0")
                );

        assertEquals(
                111.195,
                distance.doubleValue(),
                0.1
        );
    }

    @Test
    void distanceIsSymmetric() {

        BigDecimal forward =
                BookingDistanceCalculator.distanceKm(
                        number("23.7461"),
                        number("90.3742"),
                        number("23.7258"),
                        number("90.3976")
                );

        BigDecimal reverse =
                BookingDistanceCalculator.distanceKm(
                        number("23.7258"),
                        number("90.3976"),
                        number("23.7461"),
                        number("90.3742")
                );

        assertEquals(
                forward.doubleValue(),
                reverse.doubleValue(),
                0.000001
        );
    }
}
