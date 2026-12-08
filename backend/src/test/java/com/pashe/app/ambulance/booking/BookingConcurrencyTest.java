
package com.pashe.app.ambulance.booking;

import com.pashe.app.ambulance.booking.service.BookingAcceptanceService;
import com.pashe.app.ambulance.booking.service.BookingException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("dev")
class BookingConcurrencyTest {

    @Autowired
    private BookingAcceptanceService acceptanceService;

    @Autowired
    private JdbcTemplate jdbc;

    private final List<UUID> users = new ArrayList<>();
    private final List<UUID> ambulances = new ArrayList<>();
    private final List<UUID> bookings = new ArrayList<>();

    // =========================================
    // Test 1: Two operators accept one booking
    // =========================================

    @Test
    void onlyOneOperatorCanAcceptSameBooking()
            throws Exception {

        UUID requester = createUser();

        UUID operatorA = createUser();
        UUID operatorB = createUser();

        UUID ambulanceA = createAmbulance(operatorA);
        UUID ambulanceB = createAmbulance(operatorB);

        UUID bookingId = createBooking(requester);

        UUID offerA = createOffer(
                bookingId, ambulanceA
        );

        UUID offerB = createOffer(
                bookingId, ambulanceB
        );

        int successfulAcceptances = race(
                () -> tryAccept(
                        operatorA, bookingId, offerA
                ),
                () -> tryAccept(
                        operatorB, bookingId, offerB
                )
        );

        assertEquals(1, successfulAcceptances);

        assertEquals(
                "ASSIGNED",
                bookingStatus(bookingId)
        );

        assertEquals(
                1,
                countOffers(bookingId, "ACCEPTED")
        );

        assertEquals(
                1,
                countOffers(bookingId, "WITHDRAWN")
        );

        assertEquals(
                1,
                countAssignmentEvents(bookingId)
        );
    }

    // =========================================
    // Test 2: One ambulance, two bookings
    // =========================================

    @Test
    void ambulanceCannotAcceptTwoActiveBookings()
            throws Exception {

        UUID requesterA = createUser();
        UUID requesterB = createUser();

        UUID operator = createUser();
        UUID ambulance = createAmbulance(operator);

        UUID bookingA = createBooking(requesterA);
        UUID bookingB = createBooking(requesterB);

        UUID offerA = createOffer(
                bookingA, ambulance
        );

        UUID offerB = createOffer(
                bookingB, ambulance
        );

        int successfulAcceptances = race(
                () -> tryAccept(
                        operator, bookingA, offerA
                ),
                () -> tryAccept(
                        operator, bookingB, offerB
                )
        );

        assertEquals(1, successfulAcceptances);

        Integer activeBookings = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM ambulance_bookings
                WHERE assigned_ambulance_id = ?
                AND status IN (
                    'ASSIGNED',
                    'ARRIVED',
                    'IN_PROGRESS'
                )
                """,
                Integer.class,
                ambulance
        );

        assertEquals(1, activeBookings);

        assertSingleCommittedAssignment(
                bookingA, bookingB
        );
    }

    // =========================================
    // Test 3: One operator, two vehicles
    // =========================================

    @Test
    void operatorCannotAcceptTwoActiveBookings()
            throws Exception {

        UUID requesterA = createUser();
        UUID requesterB = createUser();

        UUID operator = createUser();

        UUID ambulanceA = createAmbulance(operator);
        UUID ambulanceB = createAmbulance(operator);

        UUID bookingA = createBooking(requesterA);
        UUID bookingB = createBooking(requesterB);

        UUID offerA = createOffer(
                bookingA, ambulanceA
        );

        UUID offerB = createOffer(
                bookingB, ambulanceB
        );

        int successfulAcceptances = race(
                () -> tryAccept(
                        operator, bookingA, offerA
                ),
                () -> tryAccept(
                        operator, bookingB, offerB
                )
        );

        assertEquals(1, successfulAcceptances);

        Integer activeBookings = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM ambulance_bookings
                WHERE assigned_operator_id = ?
                AND status IN (
                    'ASSIGNED',
                    'ARRIVED',
                    'IN_PROGRESS'
                )
                """,
                Integer.class,
                operator
        );

        assertEquals(1, activeBookings);

        assertSingleCommittedAssignment(
                bookingA, bookingB
        );
    }

    // =========================================
    // Concurrency helpers
    // =========================================

    private boolean tryAccept(
            UUID operator,
            UUID booking,
            UUID offer
    ) {

        try {

            acceptanceService.acceptOffer(
                    operator,
                    booking,
                    offer
            );

            return true;

        } catch (BookingException exception) {

            assertEquals(
                    BookingException.Kind.CONFLICT,
                    exception.getKind()
            );

            return false;
        }
    }

    private int race(
            Callable<Boolean> first,
            Callable<Boolean> second
    ) throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {

            Future<Boolean> firstResult =
                    executor.submit(() -> {

                        ready.countDown();
                        start.await();

                        return first.call();
                    });

            Future<Boolean> secondResult =
                    executor.submit(() -> {

                        ready.countDown();
                        start.await();

                        return second.call();
                    });

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS)
            );

            start.countDown();

            boolean firstAccepted =
                    firstResult.get(
                            15, TimeUnit.SECONDS
                    );

            boolean secondAccepted =
                    secondResult.get(
                            15, TimeUnit.SECONDS
                    );

            return (firstAccepted ? 1 : 0)
                    + (secondAccepted ? 1 : 0);

        } finally {

            start.countDown();
            executor.shutdownNow();

            assertTrue(
                    executor.awaitTermination(
                            20, TimeUnit.SECONDS
                    )
            );
        }
    }

    // =========================================
    // Synthetic test fixtures
    // =========================================

    private UUID createUser() {

        UUID id = UUID.randomUUID();

        users.add(id);

        jdbc.update(
                """
                INSERT INTO users (
                    id,
                    full_name,
                    email,
                    password_hash,
                    email_verified
                )
                VALUES (?, ?, ?, ?, TRUE)
                """,
                id,
                "Booking Test User",
                id + "@example.invalid",
                "synthetic-test-value"
        );

        return id;
    }

    private UUID createAmbulance(UUID operatorId) {

        UUID id = UUID.randomUUID();

        ambulances.add(id);

        jdbc.update(
                """
                INSERT INTO ambulance_profiles (
                    id,
                    operator_id,
                    registration_number,
                    vehicle_name,
                    vehicle_type,
                    is_available,
                    verification_status
                )
                VALUES (?, ?, ?, ?, ?, TRUE, 'APPROVED')
                """,
                id,
                operatorId,
                "TEST-" + id,
                "Test Ambulance",
                "BASIC"
        );

        jdbc.update(
                """
                INSERT INTO ambulance_locations (
                    ambulance_id,
                    latitude,
                    longitude
                )
                VALUES (?, 23.7461000, 90.3742000)
                """,
                id
        );

        return id;
    }

    private UUID createBooking(UUID requesterId) {

        UUID id = UUID.randomUUID();

        bookings.add(id);

        jdbc.update(
                """
                INSERT INTO ambulance_bookings (
                    id,
                    requester_id,
                    pickup_address,
                    pickup_latitude,
                    pickup_longitude,
                    destination_address,
                    destination_latitude,
                    destination_longitude,
                    distance_km,
                    base_fare,
                    rate_per_km,
                    distance_charge,
                    total_fare,
                    currency,
                    status,
                    broadcast_round,
                    search_radius_km,
                    next_broadcast_at
                )
                VALUES (
                    ?, ?,
                    'Test Pickup',
                    23.7461000,
                    90.3742000,
                    'Test Hospital',
                    23.7258000,
                    90.3976000,
                    5.000,
                    500.00,
                    40.00,
                    200.00,
                    700.00,
                    'BDT',
                    'SEARCHING',
                    1,
                    2.00,
                    CURRENT_TIMESTAMP + INTERVAL '5 minutes'
                )
                """,
                id,
                requesterId
        );

        return id;
    }

    private UUID createOffer(
            UUID bookingId,
            UUID ambulanceId
    ) {

        UUID id = UUID.randomUUID();

        jdbc.update(
                """
                INSERT INTO ambulance_booking_offers (
                    id,
                    booking_id,
                    ambulance_id,
                    broadcast_round,
                    distance_from_pickup_km,
                    status,
                    expires_at
                )
                VALUES (
                    ?, ?, ?, 1, 0.000, 'PENDING',
                    CURRENT_TIMESTAMP + INTERVAL '5 minutes'
                )
                """,
                id,
                bookingId,
                ambulanceId
        );

        return id;
    }

    // =========================================
    // Database assertions
    // =========================================

    private String bookingStatus(UUID bookingId) {

        return jdbc.queryForObject(
                """
                SELECT status
                FROM ambulance_bookings
                WHERE id = ?
                """,
                String.class,
                bookingId
        );
    }

    private int countOffers(
            UUID bookingId,
            String status
    ) {

        return jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM ambulance_booking_offers
                WHERE booking_id = ?
                AND status = ?
                """,
                Integer.class,
                bookingId,
                status
        );
    }

    private int countAssignmentEvents(UUID bookingId) {

        return jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM ambulance_booking_events
                WHERE booking_id = ?
                AND event_type = 'AMBULANCE_ASSIGNED'
                """,
                Integer.class,
                bookingId
        );
    }

    private void assertSingleCommittedAssignment(
            UUID bookingA,
            UUID bookingB
    ) {

        assertEquals(
                1,
                countOffers(bookingA, "ACCEPTED")
                        + countOffers(bookingB, "ACCEPTED")
        );

        assertEquals(
                1,
                countAssignmentEvents(bookingA)
                        + countAssignmentEvents(bookingB)
        );

        List<String> statuses = List.of(
                bookingStatus(bookingA),
                bookingStatus(bookingB)
        );

        assertTrue(statuses.contains("ASSIGNED"));
        assertTrue(statuses.contains("SEARCHING"));
    }

    // =========================================
    // Remove only our synthetic test data
    // =========================================

    @AfterEach
    void cleanup() {

        for (UUID booking : bookings) {

            jdbc.update(
                    "DELETE FROM ambulance_bookings WHERE id = ?",
                    booking
            );
        }

        for (UUID ambulance : ambulances) {

            jdbc.update(
                    "DELETE FROM ambulance_profiles WHERE id = ?",
                    ambulance
            );
        }

        for (UUID user : users) {

            jdbc.update(
                    "DELETE FROM users WHERE id = ?",
                    user
            );
        }
    }
}
