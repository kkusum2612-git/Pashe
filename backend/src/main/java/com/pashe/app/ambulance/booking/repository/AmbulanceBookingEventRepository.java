
package com.pashe.app.ambulance.booking.repository;

import com.pashe.app.ambulance.booking.model.AmbulanceBookingEvent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AmbulanceBookingEventRepository
        extends JpaRepository<AmbulanceBookingEvent, UUID> {

    List<AmbulanceBookingEvent>
        findByBookingIdOrderByCreatedAtAsc(
            UUID bookingId
        );
}
