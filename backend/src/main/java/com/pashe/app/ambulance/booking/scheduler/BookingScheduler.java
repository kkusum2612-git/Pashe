
package com.pashe.app.ambulance.booking.scheduler;

import com.pashe.app.ambulance.booking.model.BookingStatus;
import com.pashe.app.ambulance.booking.repository.AmbulanceBookingRepository;
import com.pashe.app.ambulance.booking.service.BookingBroadcastService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class BookingScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(BookingScheduler.class);

    private final AmbulanceBookingRepository bookingRepository;
    private final BookingBroadcastService broadcastService;

    public BookingScheduler(
            AmbulanceBookingRepository bookingRepository,
            BookingBroadcastService broadcastService
    ) {
        this.bookingRepository = bookingRepository;
        this.broadcastService = broadcastService;
    }

    @Scheduled(
            fixedDelayString =
                    "${pashe.ambulance.booking.scheduler-delay-ms:2000}",
            initialDelayString =
                    "${pashe.ambulance.booking.scheduler-delay-ms:2000}"
    )
    public void processDueBookings() {

        List<UUID> dueBookingIds =
                bookingRepository.findDueBookingIds(
                        BookingStatus.SEARCHING,
                        Instant.now()
                );

        for (UUID bookingId : dueBookingIds) {

            try {

                broadcastService.processDueBooking(
                        bookingId
                );

            } catch (RuntimeException exception) {

                log.warn(
                        "Ambulance booking broadcast failed for {}; will retry",
                        bookingId,
                        exception
                );
            }
        }
    }
}
