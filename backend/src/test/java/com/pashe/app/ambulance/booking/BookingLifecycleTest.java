
package com.pashe.app.ambulance.booking;

import com.pashe.app.ambulance.booking.model.*;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BookingLifecycleTest {

    private AmbulanceBooking createBooking() {

        return new AmbulanceBooking(
                UUID.randomUUID(),

                "Test Pickup",
                new BigDecimal("23.7461000"),
                new BigDecimal("90.3742000"),

                "Test Hospital",
                new BigDecimal("23.7258000"),
                new BigDecimal("90.3976000"),

                new BigDecimal("5.000"),
                new BigDecimal("500.00"),
                new BigDecimal("40.00"),
                new BigDecimal("200.00"),
                new BigDecimal("700.00"),
                "BDT",

                new BigDecimal("2.00"),
                Instant.now().plusSeconds(30)
        );
    }

    @Test
    void newBookingStartsSearching() {

        AmbulanceBooking booking = createBooking();

        assertEquals(
                BookingStatus.SEARCHING,
                booking.getStatus()
        );

        assertEquals(1, booking.getBroadcastRound());

        assertNull(booking.getAssignedAmbulanceId());

        assertNotNull(booking.getNextBroadcastAt());
    }

    @Test
    void bookingCanCompleteNormalLifecycle() {

        AmbulanceBooking booking = createBooking();

        UUID ambulanceId = UUID.randomUUID();
        UUID operatorId = UUID.randomUUID();

        booking.assign(
                ambulanceId,
                operatorId,
                Instant.now()
        );

        assertEquals(
                BookingStatus.ASSIGNED,
                booking.getStatus()
        );

        assertEquals(
                ambulanceId,
                booking.getAssignedAmbulanceId()
        );

        assertNull(booking.getNextBroadcastAt());

        booking.markArrived();

        assertEquals(
                BookingStatus.ARRIVED,
                booking.getStatus()
        );

        booking.startTrip();

        assertEquals(
                BookingStatus.IN_PROGRESS,
                booking.getStatus()
        );

        booking.completeTrip();

        assertEquals(
                BookingStatus.COMPLETED,
                booking.getStatus()
        );

        assertNotNull(booking.getCompletedAt());
    }

    @Test
    void searchingBookingCannotBeCompleted() {

        AmbulanceBooking booking = createBooking();

        assertThrows(
                IllegalStateException.class,
                booking::completeTrip
        );
    }

    @Test
    void assignedBookingCannotBeAssignedAgain() {

        AmbulanceBooking booking = createBooking();

        booking.assign(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.now()
        );

        assertThrows(
                IllegalStateException.class,
                () -> booking.assign(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        Instant.now()
                )
        );
    }

    @Test
    void searchingBookingCanBeCancelled() {

        AmbulanceBooking booking = createBooking();

        booking.cancel("Test cancellation");

        assertEquals(
                BookingStatus.CANCELLED,
                booking.getStatus()
        );

        assertNull(booking.getNextBroadcastAt());

        assertNotNull(booking.getCancelledAt());

        assertEquals(
                "Test cancellation",
                booking.getCancellationReason()
        );
    }

    @Test
    void activeTripCannotBeNormallyCancelled() {

        AmbulanceBooking booking = createBooking();

        booking.assign(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Instant.now()
        );

        booking.markArrived();
        booking.startTrip();

        assertThrows(
                IllegalStateException.class,
                () -> booking.cancel("Test cancellation")
        );
    }

    @Test
    void expiredOfferCannotBeAccepted() {

        Instant now = Instant.now();

        AmbulanceBookingOffer offer =
                new AmbulanceBookingOffer(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        new BigDecimal("1.500"),
                        now.minusSeconds(60),
                        now.minusSeconds(30)
                );

        assertFalse(offer.isAcceptable(now));

        assertThrows(
                IllegalStateException.class,
                () -> offer.accept(now)
        );
    }

    @Test
    void bookingCanRebroadcastAfterDeadline() {

        AmbulanceBooking booking = createBooking();

        Instant deadline = booking.getNextBroadcastAt();

        booking.rebroadcast(
                new BigDecimal("5.00"),
                deadline.plusSeconds(30),
                deadline
        );

        assertEquals(2, booking.getBroadcastRound());

        assertEquals(
                new BigDecimal("5.00"),
                booking.getSearchRadiusKm()
        );

        assertEquals(
                BookingStatus.SEARCHING,
                booking.getStatus()
        );
    }
}
