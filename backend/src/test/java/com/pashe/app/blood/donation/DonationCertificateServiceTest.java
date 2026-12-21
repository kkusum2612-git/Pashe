package com.pashe.app.blood.donation;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DonationCertificateServiceTest {
    @Test void generatesPdfForConfirmedRecordOnly() {
        var record = new DonationRecord(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                OffsetDateTime.now(), LocalDate.now(), "Test Donor", "O+", "Test Hospital");
        byte[] pdf = new DonationCertificateService().create(record);
        String raw = new String(pdf, StandardCharsets.ISO_8859_1);
        assertTrue(raw.startsWith("%PDF-1.4"));
        assertTrue(raw.endsWith("%%EOF\n"));
        assertFalse(raw.contains(record.confirmationCode().toString()));
        assertThrows(IllegalArgumentException.class, () -> new DonationCertificateService().create(
                new DonationRecord(record.id(), record.requestId(), record.donorUserId(), record.confirmationCode(), null, null, null, null, null)));
    }
}
