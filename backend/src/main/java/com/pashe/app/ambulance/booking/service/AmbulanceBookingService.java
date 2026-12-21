
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.dto.BookingDtos.*;
import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;

import com.pashe.app.ambulance.fare.FareService;
import com.pashe.app.ambulance.fare.FareDtos.*;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
public class AmbulanceBookingService {

    private final AmbulanceBookingRepository bookingRepository;

    private final AmbulanceBookingEquipmentRepository
            equipmentRepository;

    private final AmbulanceBookingOfferRepository
            offerRepository;

    private final AmbulanceBookingEventRepository
            eventRepository;

    private final FareService fareService;
    private final BookingPolicy bookingPolicy;
    private final BookingBroadcastService broadcastService;
    private final Validator validator;
    private final TransactionTemplate transactionTemplate;

    public AmbulanceBookingService(
            AmbulanceBookingRepository bookingRepository,
            AmbulanceBookingEquipmentRepository equipmentRepository,
            AmbulanceBookingOfferRepository offerRepository,
            AmbulanceBookingEventRepository eventRepository,
            FareService fareService,
            BookingPolicy bookingPolicy,
            BookingBroadcastService broadcastService,
            Validator validator,
            PlatformTransactionManager transactionManager
    ) {
        this.bookingRepository = bookingRepository;
        this.equipmentRepository = equipmentRepository;
        this.offerRepository = offerRepository;
        this.eventRepository = eventRepository;
        this.fareService = fareService;
        this.bookingPolicy = bookingPolicy;
        this.broadcastService = broadcastService;
        this.validator = validator;

        this.transactionTemplate =
                new TransactionTemplate(transactionManager);
    }

    // =========================================
    // Create a booking
    // =========================================

    public UUID createBooking(
            UUID requesterId,
            CreateBookingRequest request
    ) {
        Objects.requireNonNull(requesterId);

        if (request == null
                || !validator.validate(request).isEmpty()) {

            throw new BookingException(
                    BookingException.Kind.INVALID_REQUEST,
                    "Invalid booking request"
            );
        }

        validateEquipment(request.requiredEquipment());

        Coordinates pickup = normalizeCoordinates(
                request.pickup().coordinates()
        );

        Coordinates destination = normalizeCoordinates(
                request.destination().coordinates()
        );

        // Calculate fare using Feature 2.
        // External routing call happens before
        // opening the database transaction.

        FareResponse fare = fareService.estimateFare(
                new FareEstimateRequest(
                        pickup,
                        destination
                )
        );

        // Do not silently charge a different fare.

        if (fare.totalFare().compareTo(
                request.expectedTotalFare()
        ) != 0) {

            throw new BookingException(
                    BookingException.Kind.FARE_CHANGED,
                    "Fare has changed. Please review and confirm again.",
                    fare
            );
        }

        return transactionTemplate.execute(
                transactionStatus -> persistBooking(
                        requesterId,
                        request,
                        pickup,
                        destination,
                        fare
                )
        );
    }

    private UUID persistBooking(
            UUID requesterId,
            CreateBookingRequest request,
            Coordinates pickup,
            Coordinates destination,
            FareResponse fare
    ) {
        Instant now = Instant.now();

        AmbulanceBooking booking = new AmbulanceBooking(
                requesterId,

                request.pickup().address().trim(),
                pickup.latitude(),
                pickup.longitude(),

                request.destination().address().trim(),
                destination.latitude(),
                destination.longitude(),

                fare.distanceKm(),
                fare.baseFare(),
                fare.ratePerKm(),
                fare.distanceCharge(),
                fare.totalFare(),
                fare.currency(),

                bookingPolicy.radiusForRound(1),
                bookingPolicy.nextDeadline(now)
        );

        // Save and flush the parent booking before
        // inserting records that reference its ID.

        bookingRepository.saveAndFlush(booking);

        List<AmbulanceBookingEquipment> equipment =
                new ArrayList<>();

        for (EquipmentRequest item
                : request.requiredEquipment()) {

            equipment.add(
                    new AmbulanceBookingEquipment(
                            booking.getId(),
                            item.equipmentName(),
                            item.quantity()
                    )
            );
        }

        // Save equipment requirements before matching.

        equipmentRepository.saveAll(equipment);
        equipmentRepository.flush();

        recordEvent(
                booking.getId(),
                requesterId,
                "BOOKING_CREATED",
                "Ambulance booking requested."
        );

        // Automatically initiate the first broadcast.
        // Matching and offer creation occur inside
        // the same database transaction.

        broadcastService.broadcastInitial(booking);

        return booking.getId();
    }

    // =========================================
    // Equipment validation
    // =========================================

    private void validateEquipment(
            List<EquipmentRequest> equipment
    ) {
        Set<String> names = new HashSet<>();

        for (EquipmentRequest item : equipment) {

            String normalizedName = item.equipmentName()
                    .trim()
                    .toLowerCase(Locale.ROOT);

            if (!names.add(normalizedName)) {

                throw new BookingException(
                        BookingException.Kind.INVALID_REQUEST,
                        "Duplicate equipment: "
                                + item.equipmentName()
                );
            }
        }
    }

    private Coordinates normalizeCoordinates(
            Coordinates coordinates
    ) {
        return new Coordinates(
                coordinates.latitude().setScale(
                        7, RoundingMode.HALF_UP
                ),
                coordinates.longitude().setScale(
                        7, RoundingMode.HALF_UP
                )
        );
    }

    // =========================================
    // Cancel a booking
    // =========================================

    @Transactional
    public void cancelBooking(
            UUID actorId,
            UUID bookingId,
            String reason
    ) {
        Objects.requireNonNull(actorId);

        AmbulanceBooking booking =
                lockBooking(bookingId);

        boolean isRequester =
                actorId.equals(booking.getRequesterId());

        boolean isAssignedOperator =
                actorId.equals(
                        booking.getAssignedOperatorId()
                );

        if (!isRequester && !isAssignedOperator) {

            throw new BookingException(
                    BookingException.Kind.FORBIDDEN,
                    "You cannot cancel this booking"
            );
        }

        if (reason != null && reason.length() > 500) {

            throw new BookingException(
                    BookingException.Kind.INVALID_REQUEST,
                    "Cancellation reason is too long"
            );
        }

        try {

            booking.cancel(
                    reason == null ? null : reason.trim()
            );

        } catch (IllegalStateException exception) {

            throw new BookingException(
                    BookingException.Kind.CONFLICT,
                    exception.getMessage()
            );
        }

        resolvePendingOffers(
                booking.getId(),
                Instant.now()
        );

        recordEvent(
                booking.getId(),
                actorId,
                "BOOKING_CANCELLED",
                "Ambulance booking cancelled."
        );
    }

    // =========================================
    // Update trip status
    // =========================================

    @Transactional
    public void advanceTrip(
            UUID operatorId,
            UUID bookingId,
            BookingStatus targetStatus
    ) {
        Objects.requireNonNull(operatorId);

        AmbulanceBooking booking =
                lockBooking(bookingId);

        if (!operatorId.equals(
                booking.getAssignedOperatorId()
        )) {

            throw new BookingException(
                    BookingException.Kind.FORBIDDEN,
                    "You are not assigned to this booking"
            );
        }

        if (targetStatus == null) {

            throw new BookingException(
                    BookingException.Kind.INVALID_REQUEST,
                    "Trip status is required"
            );
        }

        String eventType;
        String description;

        try {

            switch (targetStatus) {

                case ARRIVED -> {

                    booking.markArrived();

                    eventType = "AMBULANCE_ARRIVED";

                    description =
                            "Ambulance reached the pickup location.";
                }

                case IN_PROGRESS -> {

                    booking.startTrip();

                    eventType = "TRIP_STARTED";

                    description =
                            "Ambulance trip has started.";
                }

                case COMPLETED -> {

                    booking.completeTrip();

                    eventType = "TRIP_COMPLETED";

                    description =
                            "Ambulance trip has been completed.";
                }

                default -> throw new BookingException(
                        BookingException.Kind.INVALID_REQUEST,
                        "Unsupported trip status update"
                );
            }

        } catch (IllegalStateException exception) {

            throw new BookingException(
                    BookingException.Kind.CONFLICT,
                    exception.getMessage()
            );
        }

        recordEvent(
                booking.getId(),
                operatorId,
                eventType,
                description
        );
    }

    // =========================================
    // Internal helper methods
    // =========================================

    private AmbulanceBooking lockBooking(UUID bookingId) {

        return bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(
                        () -> new BookingException(
                                BookingException.Kind.NOT_FOUND,
                                "Ambulance booking not found"
                        )
                );
    }

    private void resolvePendingOffers(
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
            UUID actorId,
            String eventType,
            String description
    ) {

        eventRepository.save(
                new AmbulanceBookingEvent(
                        bookingId,
                        actorId,
                        eventType,
                        description
                )
        );
    }
}
