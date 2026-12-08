
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.dto.BookingDtos.*;
import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;

import com.pashe.app.ambulance.profile.AmbulanceProfile;
import com.pashe.app.ambulance.profile.AmbulanceProfileRepository;

import com.pashe.app.ambulance.fare.FareDtos.Coordinates;
import com.pashe.app.ambulance.fare.FareDtos.FareResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

import static com.pashe.app.ambulance.booking.service.BookingException.Kind.*;

@Service
@Transactional(
        readOnly = true,
        isolation = Isolation.REPEATABLE_READ
)
public class BookingQueryService {

    private static final Set<BookingStatus> ACTIVE_STATUSES =
            Set.of(
                    BookingStatus.ASSIGNED,
                    BookingStatus.ARRIVED,
                    BookingStatus.IN_PROGRESS
            );

    private final AmbulanceBookingRepository bookingRepository;

    private final AmbulanceBookingEquipmentRepository
            equipmentRepository;

    private final AmbulanceBookingOfferRepository
            offerRepository;

    private final AmbulanceBookingEventRepository
            eventRepository;

    private final AmbulanceProfileRepository profileRepository;

    private final AmbulanceEligibilityService eligibilityService;

    public BookingQueryService(
            AmbulanceBookingRepository bookingRepository,
            AmbulanceBookingEquipmentRepository equipmentRepository,
            AmbulanceBookingOfferRepository offerRepository,
            AmbulanceBookingEventRepository eventRepository,
            AmbulanceProfileRepository profileRepository,
            AmbulanceEligibilityService eligibilityService
    ) {
        this.bookingRepository = bookingRepository;
        this.equipmentRepository = equipmentRepository;
        this.offerRepository = offerRepository;
        this.eventRepository = eventRepository;
        this.profileRepository = profileRepository;
        this.eligibilityService = eligibilityService;
    }

    // =========================================
    // Retrieve a particular booking
    // =========================================

    public BookingResponse getBooking(
            UUID actorId,
            UUID bookingId
    ) {

        Objects.requireNonNull(actorId);

        AmbulanceBooking booking = bookingRepository
                .findById(bookingId)
                .orElseThrow(() -> new BookingException(
                        NOT_FOUND,
                        "Booking not found"
                ));

        boolean isRequester =
                actorId.equals(booking.getRequesterId());

        boolean isAssignedOperator =
                actorId.equals(
                        booking.getAssignedOperatorId()
                );

        if (!isRequester && !isAssignedOperator) {

            throw new BookingException(
                    NOT_FOUND,
                    "Booking not found"
            );
        }

        return toBookingResponse(booking);
    }

    // =========================================
    // Retrieve requester's bookings
    // =========================================

    public List<BookingResponse> getMyBookings(
            UUID requesterId
    ) {

        Objects.requireNonNull(requesterId);

        return bookingRepository
                .findByRequesterIdOrderByCreatedAtDesc(
                        requesterId
                )
                .stream()
                .map(this::toBookingResponse)
                .toList();
    }

    // =========================================
    // Retrieve operator's incoming offers
    // =========================================

    public List<BookingOfferResponse> getMyOffers(
            UUID operatorId
    ) {

        Objects.requireNonNull(operatorId);

        List<AmbulanceProfile> profiles =
                profileRepository
                        .findByOperatorIdOrderByCreatedAtDesc(
                                operatorId
                        );

        Map<UUID, AmbulanceProfile> ownedProfiles =
                new HashMap<>();

        for (AmbulanceProfile profile : profiles) {

            ownedProfiles.put(
                    profile.getId(),
                    profile
            );
        }

        if (ownedProfiles.isEmpty()) {
            return List.of();
        }

        Instant now = Instant.now();

        List<AmbulanceBookingOffer> offers =
                offerRepository
                        .findByAmbulanceIdInAndStatusAndExpiresAtAfterOrderByOfferedAtDesc(
                                ownedProfiles.keySet(),
                                BookingOfferStatus.PENDING,
                                now
                        );

        List<BookingOfferResponse> responses =
                new ArrayList<>();

        for (AmbulanceBookingOffer offer : offers) {

            AmbulanceProfile profile =
                    ownedProfiles.get(
                            offer.getAmbulanceId()
                    );

            if (profile == null
                    || !offer.isAcceptable(now)) {
                continue;
            }

            AmbulanceBooking booking =
                    bookingRepository
                            .findById(offer.getBookingId())
                            .orElse(null);

            if (booking == null
                    || booking.getStatus()
                        != BookingStatus.SEARCHING) {

                continue;
            }

            if (booking.getBroadcastRound()
                    != offer.getBroadcastRound()) {

                continue;
            }

            if (!now.isBefore(
                    booking.getNextBroadcastAt()
            )) {

                continue;
            }

            // Recheck current ambulance eligibility.

            if (eligibilityService.eligibleDistance(
                    booking,
                    profile,
                    now
            ).isEmpty()) {

                continue;
            }

            responses.add(
                    toOfferResponse(offer, booking)
            );
        }

        return responses;
    }

    // =========================================
    // Retrieve operator's active trips
    // =========================================

    public List<BookingResponse> getMyTrips(
            UUID operatorId
    ) {

        Objects.requireNonNull(operatorId);

        return bookingRepository
                .findByAssignedOperatorIdAndStatusIn(
                        operatorId,
                        ACTIVE_STATUSES
                )
                .stream()
                .sorted(
                        Comparator.comparing(
                                AmbulanceBooking::getCreatedAt
                        ).reversed()
                )
                .map(this::toBookingResponse)
                .toList();
    }

    // =========================================
    // Map booking entity to response DTO
    // =========================================

    private BookingResponse toBookingResponse(
            AmbulanceBooking booking
    ) {

        return new BookingResponse(
                booking.getId(),
                booking.getStatus(),

                pickupView(booking),
                destinationView(booking),

                equipmentViews(booking.getId()),

                fareView(booking),

                assignedAmbulanceView(booking),

                booking.getBroadcastRound(),
                booking.getSearchRadiusKm(),
                booking.getNextBroadcastAt(),

                booking.getCreatedAt(),
                booking.getAssignedAt(),
                booking.getArrivedAt(),
                booking.getStartedAt(),
                booking.getCompletedAt(),
                booking.getCancelledAt(),

                booking.getCancellationReason(),

                eventViews(booking.getId())
        );
    }

    // =========================================
    // Map offer entity to response DTO
    // =========================================

    private BookingOfferResponse toOfferResponse(
            AmbulanceBookingOffer offer,
            AmbulanceBooking booking
    ) {

        return new BookingOfferResponse(
                offer.getId(),
                booking.getId(),
                offer.getAmbulanceId(),

                offer.getStatus(),

                pickupView(booking),
                destinationView(booking),

                equipmentViews(booking.getId()),

                fareView(booking),

                offer.getDistanceFromPickupKm(),

                offer.getBroadcastRound(),

                offer.getOfferedAt(),
                offer.getExpiresAt()
        );
    }

    // =========================================
    // Mapping helper methods
    // =========================================

    private LocationView pickupView(
            AmbulanceBooking booking
    ) {

        return new LocationView(
                booking.getPickupAddress(),
                new Coordinates(
                        booking.getPickupLatitude(),
                        booking.getPickupLongitude()
                )
        );
    }

    private LocationView destinationView(
            AmbulanceBooking booking
    ) {

        return new LocationView(
                booking.getDestinationAddress(),
                new Coordinates(
                        booking.getDestinationLatitude(),
                        booking.getDestinationLongitude()
                )
        );
    }

    private FareResponse fareView(
            AmbulanceBooking booking
    ) {

        return new FareResponse(
                booking.getDistanceKm(),
                booking.getBaseFare(),
                booking.getRatePerKm(),
                booking.getDistanceCharge(),
                booking.getTotalFare(),
                booking.getCurrency()
        );
    }

    private List<EquipmentView> equipmentViews(
            UUID bookingId
    ) {

        return equipmentRepository
                .findByBookingIdOrderByEquipmentNameAsc(
                        bookingId
                )
                .stream()
                .map(item -> new EquipmentView(
                        item.getEquipmentName(),
                        item.getQuantity()
                ))
                .toList();
    }

    private List<BookingEventView> eventViews(
            UUID bookingId
    ) {

        return eventRepository
                .findByBookingIdOrderByCreatedAtAsc(
                        bookingId
                )
                .stream()
                .map(event -> new BookingEventView(
                        event.getId(),
                        event.getEventType(),
                        event.getDescription(),
                        event.getCreatedAt()
                ))
                .toList();
    }

    private AssignedAmbulanceView assignedAmbulanceView(
            AmbulanceBooking booking
    ) {

        if (booking.getAssignedAmbulanceId() == null) {
            return null;
        }

        AmbulanceProfile profile =
                profileRepository
                        .findById(
                                booking.getAssignedAmbulanceId()
                        )
                        .orElseThrow(() -> new BookingException(
                                NOT_FOUND,
                                "Assigned ambulance not found"
                        ));

        return new AssignedAmbulanceView(
                profile.getId(),
                profile.getRegistrationNumber(),
                profile.getVehicleName(),
                profile.getVehicleType()
        );
    }
}
