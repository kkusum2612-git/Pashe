
package com.pashe.app.ambulance.booking.model;

public enum BookingStatus {
    SEARCHING,
    ASSIGNED,
    ARRIVED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    public boolean isActiveTrip() {
        return this == ASSIGNED
                || this == ARRIVED
                || this == IN_PROGRESS;
    }

    public boolean isTerminal() {
        return this == COMPLETED
                || this == CANCELLED
                || this == EXPIRED;
    }
}
