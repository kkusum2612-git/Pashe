
package com.pashe.app.ambulance.booking.service;

import java.math.BigDecimal;

public final class BookingDistanceCalculator {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private BookingDistanceCalculator() {
    }

    public static BigDecimal distanceKm(
            BigDecimal latitude1,
            BigDecimal longitude1,
            BigDecimal latitude2,
            BigDecimal longitude2
    ) {
        double lat1 = Math.toRadians(latitude1.doubleValue());
        double lat2 = Math.toRadians(latitude2.doubleValue());

        double deltaLat = lat2 - lat1;

        double deltaLon = Math.toRadians(
                longitude2.doubleValue()
                        - longitude1.doubleValue()
        );

        double a =
                Math.pow(Math.sin(deltaLat / 2), 2)
                + Math.cos(lat1)
                * Math.cos(lat2)
                * Math.pow(Math.sin(deltaLon / 2), 2);

        a = Math.max(0.0, Math.min(1.0, a));

        double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a)
        );

        return BigDecimal.valueOf(
                EARTH_RADIUS_KM * c
        );
    }
}
