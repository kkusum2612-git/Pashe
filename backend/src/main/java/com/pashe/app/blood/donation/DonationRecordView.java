package com.pashe.app.blood.donation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record DonationRecordView(UUID id, UUID requestId, LocalDate donationDate,
        OffsetDateTime confirmedAt, String bloodGroup, String hospitalName, int units) {}
