
package com.pashe.app.ambulance.booking;

import com.pashe.app.ambulance.booking.dto.BookingDtos.*;
import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;
import com.pashe.app.ambulance.booking.service.*;

import com.pashe.app.ambulance.profile.AmbulanceProfile;
import com.pashe.app.ambulance.profile.AmbulanceProfileRepository;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookingQueryServiceTest {

    private final AmbulanceBookingRepository bookingRepository =
            mock(AmbulanceBookingRepository.class);

    private final AmbulanceBookingEquipmentRepository
            equipmentRepository =
            mock(AmbulanceBookingEquipmentRepository.class);

    private final AmbulanceBookingOfferRepository
            offerRepository =
            mock(AmbulanceBookingOfferRepository.class);

    private final AmbulanceBookingEventRepository
            eventRepository =
            mock(AmbulanceBookingEventRepository.class);

    private final AmbulanceProfileRepository
            profileRepository =
            mock(AmbulanceProfileRepository.class);

    private final AmbulanceEligibilityService
            eligibilityService =
            mock(AmbulanceEligibilityService.class);

    private final BookingQueryService service =
            new BookingQueryService(
                    bookingRepository,
                    equipmentRepository,
                    offerRepository,
                    eventRepository,
                    profileRepository,
                    eligibilityService
            );

    // =========================================
    // Test 1: Requester can read own booking
    // =========================================

    @Test
    void requesterCanReadOwnBooking() {

        UUID requesterId = UUID.randomUUID();

        AmbulanceBooking booking =
                createBooking(requesterId);

        when(bookingRepository.findById(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        AmbulanceBookingEquipment equipment =
                new AmbulanceBookingEquipment(
                        booking.getId(),
                        "Oxygen Cylinder",
                        2
                );

        when(equipmentRepository
                .findByBookingIdOrderByEquipmentNameAsc(
                        booking.getId()
                ))
                .thenReturn(List.of(equipment));

        BookingResponse response =
                service.getBooking(
                        requesterId,
                        booking.getId()
                );

        assertEquals(
                booking.getId(),
                response.id()
        );

        assertEquals(
                BookingStatus.SEARCHING,
                response.status()
        );

        assertEquals(
                "Test Pickup",
                response.pickup().address()
        );

        assertEquals(
                new BigDecimal("700.00"),
                response.fare().totalFare()
        );

        assertEquals(
                1,
                response.requiredEquipment().size()
        );

        assertEquals(
                2,
                response.requiredEquipment()
                        .getFirst()
                        .quantity()
        );

        assertNull(response.assignedAmbulance());
    }

    // =========================================
    // Test 2: Assigned operator can read booking
    // =========================================

    @Test
    void assignedOperatorCanReadBooking() {

        UUID requesterId = UUID.randomUUID();
        UUID operatorId = UUID.randomUUID();
        UUID ambulanceId = UUID.randomUUID();

        AmbulanceBooking booking =
                createBooking(requesterId);

        booking.assign(
                ambulanceId,
                operatorId,
                Instant.now()
        );

        AmbulanceProfile profile =
                mock(AmbulanceProfile.class);

        when(profile.getId())
                .thenReturn(ambulanceId);

        when(profile.getVehicleName())
                .thenReturn("Test Ambulance");

        when(profile.getRegistrationNumber())
                .thenReturn("TEST-123");

        when(bookingRepository.findById(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        when(profileRepository.findById(
                ambulanceId
        )).thenReturn(Optional.of(profile));

        BookingResponse response =
                service.getBooking(
                        operatorId,
                        booking.getId()
                );

        assertEquals(
                BookingStatus.ASSIGNED,
                response.status()
        );

        assertNotNull(
                response.assignedAmbulance()
        );

        assertEquals(
                ambulanceId,
                response.assignedAmbulance()
                        .ambulanceId()
        );

        assertEquals(
                "Test Ambulance",
                response.assignedAmbulance()
                        .vehicleName()
        );
    }

    // =========================================
    // Test 3: Unrelated user cannot read booking
    // =========================================

    @Test
    void unrelatedUserCannotReadBooking() {

        AmbulanceBooking booking =
                createBooking(UUID.randomUUID());

        when(bookingRepository.findById(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        BookingException exception =
                assertThrows(
                        BookingException.class,
                        () -> service.getBooking(
                                UUID.randomUUID(),
                                booking.getId()
                        )
                );

        assertEquals(
                BookingException.Kind.NOT_FOUND,
                exception.getKind()
        );

        verifyNoInteractions(
                equipmentRepository,
                eventRepository,
                profileRepository
        );
    }

    // =========================================
    // Test 4: Operator without vehicles
    // =========================================

    @Test
    void operatorWithoutVehiclesReceivesNoOffers() {

        UUID operatorId = UUID.randomUUID();

        when(profileRepository
                .findByOperatorIdOrderByCreatedAtDesc(
                        operatorId
                ))
                .thenReturn(List.of());

        List<BookingOfferResponse> responses =
                service.getMyOffers(operatorId);

        assertTrue(responses.isEmpty());

        verifyNoInteractions(offerRepository);
    }

    // =========================================
    // Test 5: Filter invalid operator offers
    // =========================================

    @Test
    void onlyCurrentEligibleOffersAreVisible() {

        UUID operatorId = UUID.randomUUID();

        UUID eligibleAmbulanceId = UUID.randomUUID();

        UUID ineligibleAmbulanceId = UUID.randomUUID();

        AmbulanceProfile eligibleProfile =
                mock(AmbulanceProfile.class);

        AmbulanceProfile ineligibleProfile =
                mock(AmbulanceProfile.class);

        when(eligibleProfile.getId())
                .thenReturn(eligibleAmbulanceId);

        when(ineligibleProfile.getId())
                .thenReturn(ineligibleAmbulanceId);

        when(profileRepository
                .findByOperatorIdOrderByCreatedAtDesc(
                        operatorId
                ))
                .thenReturn(List.of(
                        eligibleProfile,
                        ineligibleProfile
                ));

        AmbulanceBooking booking =
                createBooking(UUID.randomUUID());

        Instant now = Instant.now();

        AmbulanceBookingOffer validOffer =
                createOffer(
                        booking.getId(),
                        eligibleAmbulanceId,
                        1,
                        now.minusSeconds(5),
                        now.plusSeconds(30)
                );

        AmbulanceBookingOffer expiredOffer =
                createOffer(
                        booking.getId(),
                        eligibleAmbulanceId,
                        1,
                        now.minusSeconds(60),
                        now.minusSeconds(30)
                );

        AmbulanceBookingOffer ineligibleOffer =
                createOffer(
                        booking.getId(),
                        ineligibleAmbulanceId,
                        1,
                        now.minusSeconds(5),
                        now.plusSeconds(30)
                );

        AmbulanceBookingOffer wrongRoundOffer =
                createOffer(
                        booking.getId(),
                        eligibleAmbulanceId,
                        2,
                        now.minusSeconds(5),
                        now.plusSeconds(30)
                );

        when(offerRepository
                .findByAmbulanceIdInAndStatusAndExpiresAtAfterOrderByOfferedAtDesc(
                        anyCollection(),
                        eq(BookingOfferStatus.PENDING),
                        any(Instant.class)
                ))
                .thenReturn(List.of(
                        validOffer,
                        expiredOffer,
                        ineligibleOffer,
                        wrongRoundOffer
                ));

        when(bookingRepository.findById(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        when(eligibilityService.eligibleDistance(
                eq(booking),
                eq(eligibleProfile),
                any(Instant.class)
        )).thenReturn(
                Optional.of(new BigDecimal("1.500"))
        );

        when(eligibilityService.eligibleDistance(
                eq(booking),
                eq(ineligibleProfile),
                any(Instant.class)
        )).thenReturn(Optional.empty());

        List<BookingOfferResponse> responses =
                service.getMyOffers(operatorId);

        assertEquals(1, responses.size());

        assertEquals(
                validOffer.getId(),
                responses.getFirst().offerId()
        );

        assertEquals(
                eligibleAmbulanceId,
                responses.getFirst().ambulanceId()
        );

        assertEquals(
                BookingOfferStatus.PENDING,
                responses.getFirst().status()
        );
    }

    // =========================================
    // Test fixture helpers
    // =========================================

    private AmbulanceBooking createBooking(
            UUID requesterId
    ) {

        AmbulanceBooking booking =
                new AmbulanceBooking(
                        requesterId,

                        "Test Pickup",
                        new BigDecimal("23.7461000"),
                        new BigDecimal("90.3742000"),

                        "Test Destination",
                        new BigDecimal("23.7258000"),
                        new BigDecimal("90.3976000"),

                        new BigDecimal("5.000"),
                        new BigDecimal("500.00"),
                        new BigDecimal("40.00"),
                        new BigDecimal("200.00"),
                        new BigDecimal("700.00"),
                        "BDT",

                        new BigDecimal("2.00"),
                        Instant.now().plusSeconds(60)
                );

        ReflectionTestUtils.setField(
                booking,
                "id",
                UUID.randomUUID()
        );

        return booking;
    }

    private AmbulanceBookingOffer createOffer(
            UUID bookingId,
            UUID ambulanceId,
            int round,
            Instant offeredAt,
            Instant expiresAt
    ) {

        AmbulanceBookingOffer offer =
                new AmbulanceBookingOffer(
                        bookingId,
                        ambulanceId,
                        round,
                        new BigDecimal("1.500"),
                        offeredAt,
                        expiresAt
                );

        ReflectionTestUtils.setField(
                offer,
                "id",
                UUID.randomUUID()
        );

        return offer;
    }
}
