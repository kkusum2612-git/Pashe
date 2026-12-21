
package com.pashe.app.ambulance.booking.repository;

import com.pashe.app.ambulance.booking.model.AmbulanceBookingOffer;
import com.pashe.app.ambulance.booking.model.BookingOfferStatus;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AmbulanceBookingOfferRepository
        extends JpaRepository<AmbulanceBookingOffer, UUID> {

    List<AmbulanceBookingOffer>
        findByBookingIdOrderByOfferedAtAsc(
            UUID bookingId
        );

    List<AmbulanceBookingOffer>
        findByBookingIdAndStatus(
            UUID bookingId,
            BookingOfferStatus status
        );

    List<AmbulanceBookingOffer>
        findByAmbulanceIdInAndStatusAndExpiresAtAfterOrderByOfferedAtDesc(
            Collection<UUID> ambulanceIds,
            BookingOfferStatus status,
            Instant now
        );

    Optional<AmbulanceBookingOffer>
        findByBookingIdAndAmbulanceIdAndBroadcastRound(
            UUID bookingId,
            UUID ambulanceId,
            int broadcastRound
        );

    boolean existsByBookingIdAndAmbulanceIdAndStatus(
            UUID bookingId,
            UUID ambulanceId,
            BookingOfferStatus status
    );
}
