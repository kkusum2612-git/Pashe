
package com.pashe.app.ambulance.booking.repository;

import com.pashe.app.ambulance.booking.model.AmbulanceBooking;
import com.pashe.app.ambulance.booking.model.BookingStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AmbulanceBookingRepository
        extends JpaRepository<AmbulanceBooking, UUID> {

    List<AmbulanceBooking>
        findByRequesterIdOrderByCreatedAtDesc(UUID requesterId);

    List<AmbulanceBooking>
        findByAssignedOperatorIdAndStatusIn(
            UUID operatorId,
            Collection<BookingStatus> statuses
        );

    boolean existsByAssignedAmbulanceIdAndStatusIn(
            UUID ambulanceId,
            Collection<BookingStatus> statuses
    );

    boolean existsByAssignedOperatorIdAndStatusIn(
            UUID operatorId,
            Collection<BookingStatus> statuses
    );

    @Query("""
        SELECT b.id
        FROM AmbulanceBooking b
        WHERE b.status = :status
        AND b.nextBroadcastAt <= :deadline
        """)
    List<UUID> findDueBookingIds(
            @Param("status") BookingStatus status,
            @Param("deadline") Instant deadline
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT b
        FROM AmbulanceBooking b
        WHERE b.id = :id
        """)
    Optional<AmbulanceBooking> findByIdForUpdate(
            @Param("id") UUID id
    );
}
