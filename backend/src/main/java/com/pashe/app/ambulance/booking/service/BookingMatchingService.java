
package com.pashe.app.ambulance.booking.service;

import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.AmbulanceBookingOfferRepository;

import com.pashe.app.ambulance.profile.AmbulanceProfile;
import com.pashe.app.ambulance.profile.AmbulanceProfileRepository;
import com.pashe.app.ambulance.profile.VerificationStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@Service
public class BookingMatchingService {

    private final AmbulanceProfileRepository profileRepository;
    private final AmbulanceBookingOfferRepository offerRepository;
    private final AmbulanceEligibilityService eligibilityService;

    public BookingMatchingService(
            AmbulanceProfileRepository profileRepository,
            AmbulanceBookingOfferRepository offerRepository,
            AmbulanceEligibilityService eligibilityService
    ) {
        this.profileRepository = profileRepository;
        this.offerRepository = offerRepository;
        this.eligibilityService = eligibilityService;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public int broadcastOffers(
            AmbulanceBooking booking,
            Instant now
    ) {

        if (booking.getStatus() != BookingStatus.SEARCHING
                || !now.isBefore(booking.getNextBroadcastAt())) {

            return 0;
        }

        List<AmbulanceProfile> profiles =
                profileRepository
                        .findByVerificationStatusOrderByCreatedAtDesc(
                                VerificationStatus.APPROVED
                        );

        List<AmbulanceBookingOffer> previousOffers =
                offerRepository
                        .findByBookingIdOrderByOfferedAtAsc(
                                booking.getId()
                        );

        Set<UUID> excludedAmbulances = new HashSet<>();

        for (AmbulanceBookingOffer previous : previousOffers) {

            // Do not repeat an offer to a vehicle
            // that already declined this booking.

            if (previous.getStatus()
                    == BookingOfferStatus.DECLINED) {

                excludedAmbulances.add(
                        previous.getAmbulanceId()
                );
            }

            // Avoid duplicate offers in the same round.

            if (previous.getBroadcastRound()
                    == booking.getBroadcastRound()) {

                excludedAmbulances.add(
                        previous.getAmbulanceId()
                );
            }
        }

        List<AmbulanceBookingOffer> newOffers =
                new ArrayList<>();

        for (AmbulanceProfile profile : profiles) {

            if (excludedAmbulances.contains(profile.getId())) {
                continue;
            }

            Optional<BigDecimal> eligibleDistance =
                    eligibilityService.eligibleDistance(
                            booking,
                            profile,
                            now
                    );

            if (eligibleDistance.isEmpty()) {
                continue;
            }

            BigDecimal distance = eligibleDistance
                    .get()
                    .setScale(3, RoundingMode.HALF_UP);

            AmbulanceBookingOffer offer =
                    new AmbulanceBookingOffer(
                            booking.getId(),
                            profile.getId(),
                            booking.getBroadcastRound(),
                            distance,
                            now,
                            booking.getNextBroadcastAt()
                    );

            newOffers.add(offer);
        }

        // Nearest ambulances first.

        newOffers.sort(
                Comparator.comparing(
                        AmbulanceBookingOffer::getDistanceFromPickupKm
                )
        );

        offerRepository.saveAll(newOffers);

        return newOffers.size();
    }
}
