package com.pashe.app.blood.request;

import java.time.OffsetDateTime;
import java.util.UUID;

public record BloodRequest(
    UUID id,
    UUID requesterUserId,
    String bloodGroup,
    int requiredUnits,
    String hospitalName,
    String urgency,
    OffsetDateTime expiresAt,
    int acceptedDonorsCount,
    int confirmedUnits,
    String status,
    OffsetDateTime createdAt,
    OffsetDateTime updatedAt,
    Double hospitalLatitude,
    Double hospitalLongitude,
    String hospitalAddress
) {
    public BloodRequest(UUID id, UUID requesterUserId, String bloodGroup,
            int requiredUnits, String hospitalName, String urgency,
            OffsetDateTime expiresAt, int acceptedDonorsCount, int confirmedUnits,
            String status, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this(id, requesterUserId, bloodGroup, requiredUnits, hospitalName, urgency,
                expiresAt, acceptedDonorsCount, confirmedUnits, status, createdAt,
                updatedAt, null, null, null);
    }

    public BloodRequest(UUID id, UUID requesterUserId, String bloodGroup,
            int requiredUnits, String hospitalName, String urgency,
            OffsetDateTime expiresAt, int acceptedDonorsCount, int confirmedUnits,
            String status, OffsetDateTime createdAt, OffsetDateTime updatedAt,
            Double hospitalLatitude, Double hospitalLongitude) {
        this(id, requesterUserId, bloodGroup, requiredUnits, hospitalName, urgency,
                expiresAt, acceptedDonorsCount, confirmedUnits, status, createdAt,
                updatedAt, hospitalLatitude, hospitalLongitude, null);
    }
}
