
package com.pashe.app.ambulance.booking.repository;

import com.pashe.app.ambulance.booking.model.AmbulanceBookingEquipment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AmbulanceBookingEquipmentRepository
        extends JpaRepository<AmbulanceBookingEquipment, UUID> {

    List<AmbulanceBookingEquipment>
        findByBookingIdOrderByEquipmentNameAsc(
            UUID bookingId
        );
}
