
package com.pashe.app.ambulance.booking.dto;

import com.pashe.app.ambulance.booking.model.BookingStatus;
import com.pashe.app.ambulance.booking.model.BookingOfferStatus;
import com.pashe.app.ambulance.fare.FareDtos.Coordinates;
import com.pashe.app.ambulance.fare.FareDtos.FareResponse;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BookingDtos {

    private BookingDtos() {
    }

    // =========================================
    // Request DTOs
    // =========================================

    public record LocationRequest(

            @NotBlank
            @Size(max = 500)
            String address,

            @NotNull
            @Valid
            Coordinates coordinates

    ) {}

    public record EquipmentRequest(

            @NotBlank
            @Size(max = 100)
            String equipmentName,

            @Min(1)
            int quantity

    ) {}

    public record CreateBookingRequest(

            @NotNull
            @Valid
            LocationRequest pickup,

            @NotNull
            @Valid
            LocationRequest destination,

            @NotNull
            @Size(max = 30)
            List<@NotNull @Valid EquipmentRequest>
                    requiredEquipment,

            @NotNull
            @DecimalMin("0.00")
            @Digits(integer = 12, fraction = 2)
            BigDecimal expectedTotalFare

    ) {}

    public record UpdateLocationRequest(

            @NotNull
            @Valid
            Coordinates coordinates

    ) {}

    public record CancelBookingRequest(

            @Size(max = 500)
            String reason

    ) {}

    // =========================================
    // Response DTOs
    // =========================================

    public record LocationView(

            String address,
            Coordinates coordinates

    ) {}

    public record EquipmentView(

            String equipmentName,
            int quantity

    ) {}

    public record AssignedAmbulanceView(

            UUID ambulanceId,
            String registrationNumber,
            String vehicleName,
            String vehicleType

    ) {}

    public record BookingEventView(

            UUID id,
            String eventType,
            String description,
            Instant createdAt

    ) {}

    public record BookingResponse(

            UUID id,
            BookingStatus status,

            LocationView pickup,
            LocationView destination,

            List<EquipmentView> requiredEquipment,

            FareResponse fare,

            AssignedAmbulanceView assignedAmbulance,

            int broadcastRound,
            BigDecimal searchRadiusKm,
            Instant nextBroadcastAt,

            Instant createdAt,
            Instant assignedAt,
            Instant arrivedAt,
            Instant startedAt,
            Instant completedAt,
            Instant cancelledAt,

            String cancellationReason,

            List<BookingEventView> events

    ) {}

    public record BookingOfferResponse(

            UUID offerId,
            UUID bookingId,
            UUID ambulanceId,

            BookingOfferStatus status,

            LocationView pickup,
            LocationView destination,

            List<EquipmentView> requiredEquipment,

            FareResponse fare,

            BigDecimal distanceFromPickupKm,

            int broadcastRound,

            Instant offeredAt,
            Instant expiresAt

    ) {}

    public record AmbulanceLocationResponse(

            UUID ambulanceId,
            Coordinates coordinates,
            Instant updatedAt

    ) {}
}
