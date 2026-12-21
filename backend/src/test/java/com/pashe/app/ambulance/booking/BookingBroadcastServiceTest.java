
package com.pashe.app.ambulance.booking;

import com.pashe.app.ambulance.booking.model.*;
import com.pashe.app.ambulance.booking.repository.*;
import com.pashe.app.ambulance.booking.service.*;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BookingBroadcastServiceTest {

    private final AmbulanceBookingRepository bookingRepository =
            mock(AmbulanceBookingRepository.class);

    private final AmbulanceBookingOfferRepository offerRepository =
            mock(AmbulanceBookingOfferRepository.class);

    private final AmbulanceBookingEventRepository eventRepository =
            mock(AmbulanceBookingEventRepository.class);

    private final BookingMatchingService matchingService =
            mock(BookingMatchingService.class);

    private final BookingPolicy policy = new BookingPolicy(
            new BigDecimal("2"),
            new BigDecimal("5"),
            new BigDecimal("10"),
            30,
            300
    );

    private final BookingBroadcastService service =
            new BookingBroadcastService(
                    bookingRepository,
                    offerRepository,
                    eventRepository,
                    matchingService,
                    policy
            );

    private AmbulanceBooking createBooking(
            Instant deadline
    ) {

        AmbulanceBooking booking = new AmbulanceBooking(
                UUID.randomUUID(),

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

                policy.radiusForRound(1),
                deadline
        );

        ReflectionTestUtils.setField(
                booking,
                "id",
                UUID.randomUUID()
        );

        return booking;
    }

    @Test
    void initialBroadcastGeneratesOffers() {

        AmbulanceBooking booking = createBooking(
                Instant.now().plusSeconds(30)
        );

        when(matchingService.broadcastOffers(
                eq(booking),
                any(Instant.class)
        )).thenReturn(2);

        service.broadcastInitial(booking);

        verify(matchingService).broadcastOffers(
                eq(booking),
                any(Instant.class)
        );

        verify(eventRepository).save(
                argThat(event ->
                        event.getEventType()
                                .equals("BOOKING_BROADCAST")
                        && event.getDescription()
                                .contains("2 ambulance offer(s)")
                )
        );

        assertEquals(
                BookingStatus.SEARCHING,
                booking.getStatus()
        );
    }

    @Test
    void overdueBookingExpandsSearchAndExpiresOldOffers() {

        Instant now = Instant.now();

        Instant deadline = now.minusSeconds(5);

        AmbulanceBooking booking =
                createBooking(deadline);

        AmbulanceBookingOffer oldOffer =
                new AmbulanceBookingOffer(
                        booking.getId(),
                        UUID.randomUUID(),
                        1,
                        new BigDecimal("1.500"),
                        deadline.minusSeconds(30),
                        deadline
                );

        when(bookingRepository.findByIdForUpdate(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        when(offerRepository.findByBookingIdAndStatus(
                booking.getId(),
                BookingOfferStatus.PENDING
        )).thenReturn(List.of(oldOffer));

        service.processDueBooking(booking.getId());

        assertEquals(
                BookingOfferStatus.EXPIRED,
                oldOffer.getStatus()
        );

        assertEquals(2, booking.getBroadcastRound());

        assertEquals(
                0,
                booking.getSearchRadiusKm()
                        .compareTo(new BigDecimal("5"))
        );

        assertTrue(
                booking.getNextBroadcastAt().isAfter(now)
        );

        verify(matchingService).broadcastOffers(
                eq(booking),
                any(Instant.class)
        );
    }

    @Test
    void finalBroadcastTimeoutExpiresBooking() {

        Instant start =
                Instant.now().minusSeconds(120);

        AmbulanceBooking booking =
                createBooking(start.plusSeconds(30));

        booking.rebroadcast(
                policy.radiusForRound(2),
                start.plusSeconds(60),
                start.plusSeconds(30)
        );

        booking.rebroadcast(
                policy.radiusForRound(3),
                start.plusSeconds(90),
                start.plusSeconds(60)
        );

        when(bookingRepository.findByIdForUpdate(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        when(offerRepository.findByBookingIdAndStatus(
                booking.getId(),
                BookingOfferStatus.PENDING
        )).thenReturn(List.of());

        service.processDueBooking(booking.getId());

        assertEquals(
                BookingStatus.EXPIRED,
                booking.getStatus()
        );

        assertNull(booking.getNextBroadcastAt());

        verifyNoInteractions(matchingService);

        verify(eventRepository).save(
                argThat(event ->
                        event.getEventType()
                                .equals("BOOKING_EXPIRED")
                )
        );
    }

    @Test
    void assignedBookingIsNotRebroadcast() {

        AmbulanceBooking booking = createBooking(
                Instant.now().plusSeconds(30)
        );

        booking.assign(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.now()
        );

        when(bookingRepository.findByIdForUpdate(
                booking.getId()
        )).thenReturn(Optional.of(booking));

        service.processDueBooking(booking.getId());

        assertEquals(
                BookingStatus.ASSIGNED,
                booking.getStatus()
        );

        verifyNoInteractions(
                matchingService,
                offerRepository,
                eventRepository
        );
    }
}
