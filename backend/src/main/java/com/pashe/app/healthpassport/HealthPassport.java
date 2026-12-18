package com.pashe.app.healthpassport;

import java.time.OffsetDateTime;

/** A limited, self-reported summary. No account identifiers are serialized. */
public record HealthPassport(String bloodGroup, String allergies,
        String medicalConditions, String currentMedicines,
        String emergencyContacts, OffsetDateTime updatedAt) {}
