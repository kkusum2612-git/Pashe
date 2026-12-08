
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;

import com.pashe.app.ambulance.profile.AmbulanceProfile;
import com.pashe.app.ambulance.profile.AmbulanceProfileRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static com.pashe.app.ambulance.booking.service.BookingException.Kind.*;

@Service
public class BookingAcceptanceService {

    private final AmbulanceBookingRepository bookingRepository;

    private final AmbulanceBookingOfferRepository offerRepository;

    private final AmbulanceBookingEventRepository eventRepository;

    private final AmbulanceProfileRepository profileRepository;

    private final AmbulanceEligibilityService eligibilityService;

    private final TransactionTemplate transactionTemplate;

    public BookingAcceptanceService(
            AmbulanceBookingRepository bookingRepository,
            AmbulanceBookingOfferRepository offerRepository,
            AmbulanceBookingEventRepository eventRepository,
            AmbulanceProfileRepository profileRepository,
            AmbulanceEligibilityService eligibilityService,
            PlatformTransactionManager transactionManager
    ) {
        this.bookingRepository = bookingRepository;
        this.offerRepository = offerRepository;
        this.eventRepository = eventRepository;
        this.profileRepository = profileRepository;
        this.eligibilityService = eligibilityService;

        this.transactionTemplate =
                new TransactionTemplate(transactionManager);
    }

    // =========================================
    // Accept booking offer
    // =========================================

    public void acceptOffer(
            UUID operatorId,
            UUID bookingId,
            UUID offerId
    ) {

        Objects.requireNonNull(operatorId);

        try {

            transactionTemplate.executeWithoutResult(
                    status -> performAcceptance(
                            operatorId,
                            bookingId,
                            offerId
                    )
            );

        } catch (DataIntegrityViolationException exception) {

            if (isAssignmentConflict(exception)) {

                throw new BookingException(
                        CONFLICT,
                        "Booking or ambulance is already assigned"
                );
            }

            throw exception;
        }
    }

    private void performAcceptance(
            UUID operatorId,
            UUID bookingId,
            UUID offerId
    ) {

        // Lock the booking first

        AmbulanceBooking booking =
                lockBooking(bookingId);

        // Retrieve the selected offer

        AmbulanceBookingOffer offer =
                findOffer(bookingId, offerId);

        // Lock the ambulance profile second

        AmbulanceProfile profile =
                lockOwnedProfile(
                        operatorId,
                        offer.getAmbulanceId()
                );

        Instant now = Instant.now();

        // Validate booking and offer

        validatePendingOffer(
                booking,
                offer,
                now
        );

        // Recheck current ambulance eligibility

        if (eligibilityService.eligibleDistance(
                booking,
                profile,
                now
        ).isEmpty()) {

            throw new BookingException(
                    CONFLICT,
                    "Ambulance is no longer eligible for this booking"
            );
        }

        // Refresh the time after eligibility queries

        now = Instant.now();

        validatePendingOffer(booking, offer, now);

        // Assign the booking

        booking.assign(
                profile.getId(),
                operatorId,
                now
        );

        offer.accept(now);

        // Withdraw remaining pending offers

        withdrawOtherOffers(
                booking.getId(),
                offer.getId(),
                now
        );

        // Store booking timeline event

        eventRepository.save(
                new AmbulanceBookingEvent(
                        booking.getId(),
                        operatorId,
                        "AMBULANCE_ASSIGNED",
                        "An ambulance operator accepted the booking."
                )
        );

        // Flush changes to check database constraints
        // before the transaction completes.

        bookingRepository.saveAndFlush(booking);
    }

    // =========================================
    // Decline booking offer
    // =========================================

    @Transactional
    public void declineOffer(
            UUID operatorId,
            UUID bookingId,
            UUID offerId
    ) {

        Objects.requireNonNull(operatorId);

        AmbulanceBooking booking =
                lockBooking(bookingId);

        AmbulanceBookingOffer offer =
                findOffer(bookingId, offerId);

        lockOwnedProfile(
                operatorId,
                offer.getAmbulanceId()
        );

        Instant now = Instant.now();

        validatePendingOffer(
                booking,
                offer,
                now
        );

        offer.decline(now);

        eventRepository.save(
                new AmbulanceBookingEvent(
                        bookingId,
                        operatorId,
                        "OFFER_DECLINED",
                        "An ambulance operator declined the offer."
                )
        );
    }

    // =========================================
    // Validation and locking
    // =========================================

    private AmbulanceBooking lockBooking(UUID bookingId) {

        return bookingRepository
                .findByIdForUpdate(bookingId)
                .orElseThrow(
                        () -> new BookingException(
                                NOT_FOUND,
                                "Booking not found"
                        )
                );
    }

    private AmbulanceBookingOffer findOffer(
            UUID bookingId,
            UUID offerId
    ) {

        AmbulanceBookingOffer offer =
                offerRepository.findById(offerId)
                        .orElseThrow(
                                () -> new BookingException(
                                        NOT_FOUND,
                                        "Booking offer not found"
                                )
                        );

        if (!bookingId.equals(offer.getBookingId())) {

            throw new BookingException(
                    NOT_FOUND,
                    "Booking offer not found"
            );
        }

        return offer;
    }

    private AmbulanceProfile lockOwnedProfile(
            UUID operatorId,
            UUID ambulanceId
    ) {

        AmbulanceProfile profile =
                profileRepository
                        .findByIdForUpdate(ambulanceId)
                        .orElseThrow(
                                () -> new BookingException(
                                        NOT_FOUND,
                                        "Ambulance not found"
                                )
                        );

        if (!operatorId.equals(
                profile.getOperatorId()
        )) {

            throw new BookingException(
                    FORBIDDEN,
                    "You do not own this ambulance"
            );
        }

        return profile;
    }

    private void validatePendingOffer(
            AmbulanceBooking booking,
            AmbulanceBookingOffer offer,
            Instant now
    ) {

        if (booking.getStatus()
                != BookingStatus.SEARCHING) {

            throw new BookingException(
                    CONFLICT,
                    "Booking is no longer searching"
            );
        }

        if (offer.getBroadcastRound()
                != booking.getBroadcastRound()) {

            throw new BookingException(
                    CONFLICT,
                    "Offer belongs to an expired broadcast round"
            );
        }

        if (!now.isBefore(
                booking.getNextBroadcastAt()
        ) || !offer.isAcceptable(now)) {

            throw new BookingException(
                    CONFLICT,
                    "Booking offer has expired or been resolved"
            );
        }
    }

    private void withdrawOtherOffers(
            UUID bookingId,
            UUID acceptedOfferId,
            Instant now
    ) {

        List<AmbulanceBookingOffer> offers =
                offerRepository.findByBookingIdAndStatus(
                        bookingId,
                        BookingOfferStatus.PENDING
                );

        for (AmbulanceBookingOffer offer : offers) {

            if (offer.getId().equals(acceptedOfferId)) {
                continue;
            }

            if (!now.isBefore(offer.getExpiresAt())) {
                offer.expire(now);
            } else {
                offer.withdraw(now);
            }
        }
    }

    // =========================================
    // Database conflict handling
    // =========================================

    private boolean isAssignmentConflict(
            Throwable exception
    ) {

        Throwable current = exception;

        while (current != null) {

            String message = current.getMessage();

            if (message != null && (
                    message.contains(
                            "ambulance_one_active_booking_idx"
                    )
                    || message.contains(
                            "ambulance_operator_one_active_booking_idx"
                    )
                    || message.contains(
                            "ambulance_one_accepted_offer_idx"
                    )
            )) {

                return true;
            }

            current = current.getCause();
        }

        return false;
    }
}
