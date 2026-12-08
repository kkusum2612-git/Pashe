
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class BookingBroadcastService {

    private final AmbulanceBookingRepository bookingRepository;
    private final AmbulanceBookingOfferRepository offerRepository;
    private final AmbulanceBookingEventRepository eventRepository;

    private final BookingMatchingService matchingService;
    private final BookingPolicy bookingPolicy;

    public BookingBroadcastService(
            AmbulanceBookingRepository bookingRepository,
            AmbulanceBookingOfferRepository offerRepository,
            AmbulanceBookingEventRepository eventRepository,
            BookingMatchingService matchingService,
            BookingPolicy bookingPolicy
    ) {
        this.bookingRepository = bookingRepository;
        this.offerRepository = offerRepository;
        this.eventRepository = eventRepository;
        this.matchingService = matchingService;
        this.bookingPolicy = bookingPolicy;
    }

    // =========================================
    // Initial booking broadcast
    // =========================================

    @Transactional(propagation = Propagation.MANDATORY)
    public void broadcastInitial(
            AmbulanceBooking booking
    ) {

        if (booking.getStatus() != BookingStatus.SEARCHING
                || booking.getBroadcastRound() != 1) {

            throw new BookingException(
                    BookingException.Kind.CONFLICT,
                    "Invalid initial broadcast state"
            );
        }

        broadcastCurrentRound(
                booking,
                Instant.now()
        );
    }

    // =========================================
    // Process expired broadcast round
    // =========================================

    @Transactional
    public void processDueBooking(UUID bookingId) {

        AmbulanceBooking booking = bookingRepository
                .findByIdForUpdate(bookingId)
                .orElse(null);

        if (booking == null) {
            return;
        }

        // Recheck after acquiring the lock.
        // An operator might already have accepted.

        if (booking.getStatus() != BookingStatus.SEARCHING) {
            return;
        }

        Instant now = Instant.now();

        if (now.isBefore(booking.getNextBroadcastAt())) {
            return;
        }

        resolvePreviousOffers(
                booking.getId(),
                now
        );

        // No more rounds remaining.

        if (booking.getBroadcastRound()
                >= bookingPolicy.maxRounds()) {

            booking.expire(now);

            recordEvent(
                    booking.getId(),
                    "BOOKING_EXPIRED",
                    "No eligible ambulance accepted within the search period."
            );

            return;
        }

        // Expand the search radius.

        int nextRound =
                booking.getBroadcastRound() + 1;

        booking.rebroadcast(
                bookingPolicy.radiusForRound(nextRound),
                bookingPolicy.nextDeadline(now),
                now
        );

        broadcastCurrentRound(
                booking,
                now
        );
    }

    // =========================================
    // Generate offers for current round
    // =========================================

    private void broadcastCurrentRound(
            AmbulanceBooking booking,
            Instant now
    ) {

        int offerCount = matchingService.broadcastOffers(
                booking,
                now
        );

        String description =
                "Broadcast round "
                + booking.getBroadcastRound()
                + ": searching within "
                + booking.getSearchRadiusKm()
                        .stripTrailingZeros()
                        .toPlainString()
                + " km. "
                + offerCount
                + " ambulance offer(s) created.";

        recordEvent(
                booking.getId(),
                "BOOKING_BROADCAST",
                description
        );
    }

    // =========================================
    // Resolve offers from previous rounds
    // =========================================

    private void resolvePreviousOffers(
            UUID bookingId,
            Instant now
    ) {

        List<AmbulanceBookingOffer> pendingOffers =
                offerRepository.findByBookingIdAndStatus(
                        bookingId,
                        BookingOfferStatus.PENDING
                );

        for (AmbulanceBookingOffer offer : pendingOffers) {

            if (!now.isBefore(offer.getExpiresAt())) {

                offer.expire(now);

            } else {

                offer.withdraw(now);
            }
        }
    }

    private void recordEvent(
            UUID bookingId,
            String eventType,
            String description
    ) {

        eventRepository.save(
                new AmbulanceBookingEvent(
                        bookingId,
                        null,
                        eventType,
                        description
                )
        );
    }
}
