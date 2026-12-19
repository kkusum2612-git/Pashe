
package com.pashe.app.medicine.pharmacy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

final class UrgentMedicineDtos {
    private UrgentMedicineDtos() {}

    enum Status { OPEN, RESERVED, COLLECTED, COMPLETED, CANCELLED, EXPIRED }

    record Create(@NotNull UUID eventId,
                  @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
                  @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
                  UUID prescriptionId, @NotEmpty @Size(max = 8) List<@NotNull @Valid Requested> items) {}

    record Requested(@NotNull UUID medicineId, @NotNull @Min(1) @Max(500) Integer quantity,
                     @NotNull Boolean allowAlternative, UUID userMedicineId) {}

    record ReplyInput(@NotNull UUID requestedId, UUID offeredId, @NotNull @Min(0) @Max(500) Integer quantity) {}
    record Reply(@NotEmpty @Size(max = 8) List<@NotNull @Valid ReplyInput> items) {}
    record Reservation(@NotNull UUID pharmacyId) {}
    record PurchaseInput(@NotNull UUID requestedId, @NotNull @Min(0) @Max(500) Integer quantity) {}
    record Purchase(@NotEmpty @Size(max = 8) List<@NotNull @Valid PurchaseInput> items) {}

    record Line(UUID medicineId, String medicineName, int quantity, boolean allowAlternative,
                boolean alternativeEligible, UUID userMedicineId) {}
    record Offer(UUID requestedId, UUID offeredId, String offeredName, int quantity, BigDecimal estimatedUnitPrice) {}
    record Pickup(UUID requestedId, int quantity, boolean restocked) {}
    record PharmacyReply(UUID pharmacyId, String shopName, String address, String phone, BigDecimal distanceKm,
                         boolean open, OffsetDateTime openUntil, boolean allAvailable,
                         BigDecimal responseRate, List<Offer> items) {}
    record PatientView(UUID id, Status status, OffsetDateTime expiresAt, int radiusKm, long invitedCount,
                       UUID reservedPharmacyId, OffsetDateTime holdUntil, List<Line> items,
                       List<PharmacyReply> replies, List<Pickup> purchases) {}
    record InboxView(UUID id, Status status, OffsetDateTime expiresAt, OffsetDateTime holdUntil,
                     boolean hasPrescription, BigDecimal distanceKm, String patientName, String patientPhone,
                     List<Line> items, List<Offer> reply) {}
    record Alternative(UUID id, String brandName, String form) {}
}
