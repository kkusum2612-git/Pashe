
package com.pashe.app.ambulance.booking;

import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.AmbulanceBookingOfferRepository;
import com.pashe.app.ambulance.booking.service.*;

import com.pashe.app.ambulance.profile.*;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookingMatchingServiceTest {

    @Test
    void onlyEligibleAmbulancesReceiveNewOffers() {

        AmbulanceProfileRepository profileRepository =
                mock(AmbulanceProfileRepository.class);

        AmbulanceBookingOfferRepository offerRepository =
                mock(AmbulanceBookingOfferRepository.class);

        AmbulanceEligibilityService eligibilityService =
                mock(AmbulanceEligibilityService.class);

        BookingMatchingService service =
                new BookingMatchingService(
                        profileRepository,
                        offerRepository,
                        eligibilityService
                );

        Instant now = Instant.now();

        UUID bookingId = UUID.randomUUID();

        AmbulanceBooking booking =
                mock(AmbulanceBooking.class);

        when(booking.getId()).thenReturn(bookingId);

        when(booking.getStatus())
                .thenReturn(BookingStatus.SEARCHING);

        when(booking.getBroadcastRound()).thenReturn(2);

        when(booking.getNextBroadcastAt())
                .thenReturn(now.plusSeconds(30));

        AmbulanceProfile eligible = profile();
        AmbulanceProfile ineligible = profile();
        AmbulanceProfile declined = profile();
        AmbulanceProfile duplicate = profile();

        AmbulanceBookingOffer declinedOffer =
                new AmbulanceBookingOffer(
                        bookingId,
                        declined.getId(),
                        1,
                        new BigDecimal("1.000"),
                        now.minusSeconds(60),
                        now.minusSeconds(30)
                );

        declinedOffer.decline(
                now.minusSeconds(45)
        );

        AmbulanceBookingOffer existingOffer =
                new AmbulanceBookingOffer(
                        bookingId,
                        duplicate.getId(),
                        2,
                        new BigDecimal("2.000"),
                        now.minusSeconds(1),
                        now.plusSeconds(30)
                );

        when(profileRepository
                .findByVerificationStatusOrderByCreatedAtDesc(
                        VerificationStatus.APPROVED
                ))
                .thenReturn(List.of(
                        eligible,
                        ineligible,
                        declined,
                        duplicate
                ));

        when(offerRepository
                .findByBookingIdOrderByOfferedAtAsc(
                        bookingId
                ))
                .thenReturn(List.of(
                        declinedOffer,
                        existingOffer
                ));

        when(eligibilityService.eligibleDistance(
                booking,
                eligible,
                now
        )).thenReturn(
                Optional.of(new BigDecimal("3.4567"))
        );

        when(eligibilityService.eligibleDistance(
                booking,
                ineligible,
                now
        )).thenReturn(Optional.empty());

        int offerCount =
                service.broadcastOffers(booking, now);

        assertEquals(1, offerCount);

        verify(eligibilityService, never())
                .eligibleDistance(
                        booking,
                        declined,
                        now
                );

        verify(eligibilityService, never())
                .eligibleDistance(
                        booking,
                        duplicate,
                        now
                );

        verify(offerRepository).saveAll(
                argThat(items -> {

                    var iterator = items.iterator();

                    if (!iterator.hasNext()) {
                        return false;
                    }

                    AmbulanceBookingOffer offer =
                            iterator.next();

                    return offer.getAmbulanceId()
                            .equals(eligible.getId())
                            && offer.getBroadcastRound() == 2
                            && offer.getStatus()
                                == BookingOfferStatus.PENDING
                            && offer.getDistanceFromPickupKm()
                                .equals(new BigDecimal("3.457"))
                            && !iterator.hasNext();
                })
        );
    }

    private AmbulanceProfile profile() {

        AmbulanceProfile profile =
                mock(AmbulanceProfile.class);

        when(profile.getId())
                .thenReturn(UUID.randomUUID());

        return profile;
    }
}
