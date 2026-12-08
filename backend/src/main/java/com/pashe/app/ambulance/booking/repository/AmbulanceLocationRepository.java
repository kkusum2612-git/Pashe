
package com.pashe.app.ambulance.booking.repository;

import com.pashe.app.ambulance.booking.model.AmbulanceLocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AmbulanceLocationRepository
        extends JpaRepository<AmbulanceLocation, UUID> {

    List<AmbulanceLocation>
        findByUpdatedAtGreaterThanEqual(Instant cutoff);
}
