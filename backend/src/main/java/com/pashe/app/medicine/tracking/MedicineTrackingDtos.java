
package com.pashe.app.medicine.tracking;

import com.pashe.app.medicine.schedule.MedicineScheduleRules.Slot;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class MedicineTrackingDtos {
    private MedicineTrackingDtos() {}

    public enum Action { TAKEN, SKIPPED }
    public enum Outcome { TAKEN, TAKEN_LATE, SKIPPED }
    public enum SkipReason { FORGOT, SIDE_EFFECTS, RAN_OUT, DOCTOR_STOPPED, OTHER }

    public record RecordDose(@NotNull UUID eventId, @NotNull UUID medicineId,
                             LocalDate scheduleDate, Slot slot, @NotNull Action action,
                             SkipReason skipReason, @NotNull Instant recordedAt) {}

    public record DoseLog(UUID eventId, UUID medicineId, String medicineName,
                          LocalDate date, Slot slot, Outcome outcome, SkipReason skipReason,
                          OffsetDateTime scheduledAt, OffsetDateTime recordedAt, BigDecimal quantity,
                          String unit, UUID loggedBy) {}

    public record AddStock(@NotNull UUID eventId,
                           @NotNull @DecimalMin("0.001") @Digits(integer = 9, fraction = 3) BigDecimal quantity) {}

    public record Stock(UUID medicineId, BigDecimal remainingQuantity, boolean low) {}
}
