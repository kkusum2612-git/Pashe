
package com.pashe.app.medicine.pharmacy;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

final class PharmacyApplicationDtos {
    private PharmacyApplicationDtos() {}

    enum Status { PENDING, APPROVED, REJECTED, SUSPENDED }

    record Application(
        @NotBlank @Size(max = 120) String shopName,
        @NotBlank @Size(max = 120) String ownerName,
        @NotBlank @Pattern(regexp = "(?:\\+8801|01)[3-9]\\d{8}") String phone,
        @NotBlank @Size(max = 300) String address,
        @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6) BigDecimal longitude,
        @NotBlank @Size(max = 100) String licenceNumber,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal discountPercent
    ) {}

    record View(UUID id, String shopName, String ownerName, String phone, String address, BigDecimal latitude,
                BigDecimal longitude, String licenceNumber, BigDecimal discountPercent, Status status,
                String reviewReason, boolean phoneVerified, String phoneVerificationMode, OffsetDateTime updatedAt) {}

    record Review(@NotNull Status status, @Size(max = 300) String reason) {}
}
