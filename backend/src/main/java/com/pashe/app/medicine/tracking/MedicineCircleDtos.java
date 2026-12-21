
package com.pashe.app.medicine.tracking;

import com.pashe.app.medicine.schedule.MedicineScheduleRules.Slot;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class MedicineCircleDtos {
    private MedicineCircleDtos() {}

    public enum Detection { MISSED, UNKNOWN }

    public record Permission(UUID membershipId, boolean owner, String name, boolean shareEnabled,
                             boolean alertsEnabled) {}

    public record Preference(@NotNull Boolean enabled) {}

    public record Alert(UUID id, UUID ownerId, String ownerName, UUID medicineId, String medicineName,
                        LocalDate date, Slot slot, OffsetDateTime scheduledAt, Detection detection,
                        UUID checkingBy, String checkingName, boolean resolved) {}
}
