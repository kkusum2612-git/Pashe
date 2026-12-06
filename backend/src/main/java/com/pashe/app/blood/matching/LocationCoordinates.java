package com.pashe.app.blood.matching;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class LocationCoordinates {
    private LocationCoordinates() {}

    public static void validateOptional(Double latitude, Double longitude) {
        if (latitude == null && longitude == null) return;
        if (latitude == null || longitude == null
                || !Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < -90 || latitude > 90
                || longitude < -180 || longitude > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Provide a valid latitude and longitude together");
        }
    }
}
