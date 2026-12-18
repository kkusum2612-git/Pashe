package com.pashe.app.blood.donation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Internal model; never serialize the secret code in a history response. */
public record DonationRecord(UUID id, UUID requestId, UUID donorUserId, UUID confirmationCode,
        OffsetDateTime confirmedAt, LocalDate donationDate, String donorName,
        String donorBloodGroup, String hospitalName) {
    public boolean confirmed() { return confirmedAt != null; }
    public DonationRecordView view() {
        return new DonationRecordView(id, requestId, donationDate, confirmedAt,
                donorBloodGroup, hospitalName, 1);
    }
}
