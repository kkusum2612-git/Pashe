
package com.pashe.app.ambulance.booking.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "ambulance_booking_events")
public class AmbulanceBookingEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "event_type",
            nullable = false, length = 50)
    private String eventType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "created_at",
            nullable = false, updatable = false)
    private Instant createdAt;

    protected AmbulanceBookingEvent() {
    }

    public AmbulanceBookingEvent(
            UUID bookingId,
            UUID actorId,
            String eventType,
            String description
    ) {
        this.bookingId = Objects.requireNonNull(bookingId);
        this.actorId = actorId;

        if (eventType == null
                || eventType.isBlank()
                || eventType.trim().length() > 50) {
            throw new IllegalArgumentException(
                    "Invalid event type"
            );
        }

        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException(
                    "Event description is required"
            );
        }

        this.eventType = eventType.trim();
        this.description = description.trim();
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
