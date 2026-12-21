
package com.pashe.app.medicine.pharmacy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

final class PharmacyOperationsDtos {
    private PharmacyOperationsDtos() {}

    enum OverrideMode { NORMAL, LATE, CLOSED }
    enum StockState { IN_STOCK, LOW, OUT }
    enum PublicStockState { IN_STOCK, LOW, OUT, UNCONFIRMED }

    record WeeklyHour(@NotNull @Min(1) @Max(7) Integer weekday, @NotNull LocalTime opensAt, @NotNull LocalTime closesAt) {}
    record HoursRequest(@NotNull @Size(max = 7) List<@NotNull @Valid WeeklyHour> hours) {}
    record OverrideRequest(@NotNull OverrideMode mode, OffsetDateTime until) {}
    record Opening(boolean open, OffsetDateTime openUntil, OffsetDateTime reopenAt) {}
    record Hours(List<WeeklyHour> hours, OverrideMode mode, OffsetDateTime until, Opening opening) {}
    record StockInput(@NotNull StockState status, @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal priceOverride) {}
    record Stock(UUID medicineId, String medicineName, StockState status, BigDecimal priceOverride,
                 BigDecimal mrp, OffsetDateTime updatedAt) {}
    record PublicStock(UUID medicineId, String medicineName, PublicStockState status, BigDecimal estimatedPrice,
                       OffsetDateTime updatedAt) {}
    record Shop(UUID id, String shopName, String address, String phone, BigDecimal latitude, BigDecimal longitude,
                BigDecimal discountPercent, boolean demoVerification, Opening opening, BigDecimal responseRate) {}
}
