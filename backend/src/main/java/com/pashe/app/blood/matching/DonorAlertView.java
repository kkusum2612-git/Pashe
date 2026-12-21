package com.pashe.app.blood.matching;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Donor-scoped projection; no requester identity or donor coordinates. */
public record DonorAlertView(UUID requestId, String bloodGroup, int requiredUnits,
        String hospitalName, String hospitalAddress, Double hospitalLatitude, Double hospitalLongitude,
        String urgency, OffsetDateTime expiresAt,
        double distanceKm, OffsetDateTime notifiedAt, String responseStatus,
        OffsetDateTime respondedAt, String requestStatus, boolean canRespond, boolean donationConfirmed) {
    public DonorAlertView(UUID requestId, String bloodGroup, int requiredUnits, String hospitalName,
            String hospitalAddress, Double hospitalLatitude, Double hospitalLongitude, String urgency,
            OffsetDateTime expiresAt, double distanceKm, OffsetDateTime notifiedAt, String responseStatus,
            OffsetDateTime respondedAt, String requestStatus, boolean canRespond) {
        this(requestId, bloodGroup, requiredUnits, hospitalName, hospitalAddress, hospitalLatitude,
                hospitalLongitude, urgency, expiresAt, distanceKm, notifiedAt, responseStatus,
                respondedAt, requestStatus, canRespond, false);
    }
}
