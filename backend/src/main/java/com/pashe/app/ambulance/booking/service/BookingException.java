
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.fare.FareDtos.FareResponse;

public class BookingException extends RuntimeException {

    public enum Kind {
        NOT_FOUND,
        FORBIDDEN,
        INVALID_REQUEST,
        CONFLICT,
        FARE_CHANGED
    }

    private final Kind kind;
    private final FareResponse currentFare;

    public BookingException(
            Kind kind,
            String message
    ) {
        this(kind, message, null);
    }

    public BookingException(
            Kind kind,
            String message,
            FareResponse currentFare
    ) {
        super(message);
        this.kind = kind;
        this.currentFare = currentFare;
    }

    public Kind getKind() {
        return kind;
    }

    public FareResponse getCurrentFare() {
        return currentFare;
    }
}
