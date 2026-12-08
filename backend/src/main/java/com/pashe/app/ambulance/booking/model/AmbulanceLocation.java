
package com.pashe.app.ambulance.booking.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ambulance_locations")
public class AmbulanceLocation {

    @Id
    @Column(name = "ambulance_id")
    private UUID ambulanceId;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AmbulanceLocation() {
    }

    public AmbulanceLocation(
            UUID ambulanceId,
            BigDecimal latitude,
            BigDecimal longitude
    ) {
        this.ambulanceId = ambulanceId;
        updateLocation(latitude, longitude);
    }

    public void updateLocation(
            BigDecimal latitude,
            BigDecimal longitude
    ) {
        if (latitude == null
                || latitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || latitude.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new IllegalArgumentException("Invalid latitude");
        }

        if (longitude == null
                || longitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || longitude.compareTo(BigDecimal.valueOf(180)) > 0) {
            throw new IllegalArgumentException("Invalid longitude");
        }

        this.latitude = latitude;
        this.longitude = longitude;
        this.updatedAt = Instant.now();
    }

    public UUID getAmbulanceId() {
        return ambulanceId;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
