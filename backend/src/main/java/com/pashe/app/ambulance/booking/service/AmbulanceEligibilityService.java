
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;

import com.pashe.app.ambulance.profile.AmbulanceProfile;
import com.pashe.app.ambulance.profile.AmbulanceEquipment;
import com.pashe.app.ambulance.profile.AmbulanceEquipmentRepository;
import com.pashe.app.ambulance.profile.VerificationStatus;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Service
public class AmbulanceEligibilityService {

    private static final Set<BookingStatus> ACTIVE_STATUSES =
            Set.of(
                    BookingStatus.ASSIGNED,
                    BookingStatus.ARRIVED,
                    BookingStatus.IN_PROGRESS
            );

    private final AmbulanceBookingRepository bookingRepository;

    private final AmbulanceBookingEquipmentRepository
            bookingEquipmentRepository;

    private final AmbulanceEquipmentRepository
            ambulanceEquipmentRepository;

    private final AmbulanceLocationRepository locationRepository;

    private final BookingPolicy bookingPolicy;

    public AmbulanceEligibilityService(
            AmbulanceBookingRepository bookingRepository,
            AmbulanceBookingEquipmentRepository bookingEquipmentRepository,
            AmbulanceEquipmentRepository ambulanceEquipmentRepository,
            AmbulanceLocationRepository locationRepository,
            BookingPolicy bookingPolicy
    ) {
        this.bookingRepository = bookingRepository;
        this.bookingEquipmentRepository = bookingEquipmentRepository;
        this.ambulanceEquipmentRepository = ambulanceEquipmentRepository;
        this.locationRepository = locationRepository;
        this.bookingPolicy = bookingPolicy;
    }

    public Optional<BigDecimal> eligibleDistance(
            AmbulanceBooking booking,
            AmbulanceProfile profile,
            Instant now
    ) {

        // Check verification and availability

        if (profile.getVerificationStatus()
                != VerificationStatus.APPROVED
                || !profile.isAvailable()) {

            return Optional.empty();
        }

        // Check whether the vehicle is already busy

        if (bookingRepository
                .existsByAssignedAmbulanceIdAndStatusIn(
                        profile.getId(),
                        ACTIVE_STATUSES
                )) {

            return Optional.empty();
        }

        // Check whether the operator is already busy

        if (bookingRepository
                .existsByAssignedOperatorIdAndStatusIn(
                        profile.getOperatorId(),
                        ACTIVE_STATUSES
                )) {

            return Optional.empty();
        }

        // Check latest ambulance location

        Optional<AmbulanceLocation> locationResult =
                locationRepository.findById(profile.getId());

        if (locationResult.isEmpty()) {
            return Optional.empty();
        }

        AmbulanceLocation location = locationResult.get();

        if (location.getUpdatedAt().isBefore(
                bookingPolicy.locationCutoff(now)
        ) || location.getUpdatedAt().isAfter(now)) {

            return Optional.empty();
        }

        // Calculate distance from pickup

        BigDecimal distance =
                BookingDistanceCalculator.distanceKm(
                        location.getLatitude(),
                        location.getLongitude(),
                        booking.getPickupLatitude(),
                        booking.getPickupLongitude()
                );

        if (distance.compareTo(
                booking.getSearchRadiusKm()
        ) > 0) {

            return Optional.empty();
        }

        // Check equipment requirements

        if (!hasRequiredEquipment(
                booking.getId(),
                profile.getId()
        )) {
            return Optional.empty();
        }

        return Optional.of(distance);
    }

    private boolean hasRequiredEquipment(
            UUID bookingId,
            UUID ambulanceId
    ) {

        List<AmbulanceBookingEquipment> required =
                bookingEquipmentRepository
                        .findByBookingIdOrderByEquipmentNameAsc(
                                bookingId
                        );

        List<AmbulanceEquipment> available =
                ambulanceEquipmentRepository
                        .findByAmbulanceIdOrderByEquipmentNameAsc(
                                ambulanceId
                        );

        Map<String, Integer> availableQuantities =
                new HashMap<>();

        for (AmbulanceEquipment item : available) {

            availableQuantities.merge(
                    normalizeName(item.getEquipmentName()),
                    item.getQuantity(),
                    Math::max
            );
        }

        for (AmbulanceBookingEquipment item : required) {

            int availableQuantity =
                    availableQuantities.getOrDefault(
                            normalizeName(
                                    item.getEquipmentName()
                            ),
                            0
                    );

            if (availableQuantity < item.getQuantity()) {
                return false;
            }
        }

        return true;
    }

    private String normalizeName(String name) {

        return name.trim()
                .toLowerCase(Locale.ROOT);
    }
}
