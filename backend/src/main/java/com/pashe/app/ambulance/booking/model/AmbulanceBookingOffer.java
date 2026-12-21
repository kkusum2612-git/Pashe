
package com.pashe.app.ambulance.booking.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "ambulance_booking_offers")
public class AmbulanceBookingOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "ambulance_id", nullable = false)
    private UUID ambulanceId;

    @Column(name = "broadcast_round", nullable = false)
    private int broadcastRound;

    @Column(name = "distance_from_pickup_km",
            nullable = false, precision = 12, scale = 3)
    private BigDecimal distanceFromPickupKm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingOfferStatus status;

    @Column(name = "offered_at", nullable = false)
    private Instant offeredAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected AmbulanceBookingOffer() {
    }

    public AmbulanceBookingOffer(
            UUID bookingId,
            UUID ambulanceId,
            int broadcastRound,
            BigDecimal distanceFromPickupKm,
            Instant offeredAt,
            Instant expiresAt
    ) {
        this.bookingId = Objects.requireNonNull(bookingId);
        this.ambulanceId = Objects.requireNonNull(ambulanceId);

        if (broadcastRound <= 0) {
            throw new IllegalArgumentException(
                    "Invalid broadcast round"
            );
        }

        if (distanceFromPickupKm == null
                || distanceFromPickupKm.signum() < 0) {
            throw new IllegalArgumentException(
                    "Invalid pickup distance"
            );
        }

        if (offeredAt == null || expiresAt == null
                || !expiresAt.isAfter(offeredAt)) {
            throw new IllegalArgumentException(
                    "Invalid offer expiration time"
            );
        }

        this.broadcastRound = broadcastRound;
        this.distanceFromPickupKm = distanceFromPickupKm;
        this.offeredAt = offeredAt;
        this.expiresAt = expiresAt;
        this.status = BookingOfferStatus.PENDING;
    }

    public boolean isAcceptable(Instant now) {
        return status == BookingOfferStatus.PENDING
                && !now.isBefore(offeredAt)
                && now.isBefore(expiresAt);
    }

    public void accept(Instant now) {
        if (!isAcceptable(now)) {
            throw new IllegalStateException(
                    "Offer is no longer available"
            );
        }

        resolve(BookingOfferStatus.ACCEPTED, now);
    }

    public void decline(Instant now) {
        if (!isAcceptable(now)) {
            throw new IllegalStateException(
                    "Offer is no longer available"
            );
        }

        resolve(BookingOfferStatus.DECLINED, now);
    }

    public void expire(Instant now) {
        if (now.isBefore(expiresAt)) {
            throw new IllegalStateException(
                    "Offer has not expired yet"
            );
        }

        resolve(BookingOfferStatus.EXPIRED, now);
    }

    public void withdraw(Instant now) {
        resolve(BookingOfferStatus.WITHDRAWN, now);
    }

    private void resolve(
            BookingOfferStatus newStatus,
            Instant now
    ) {
        if (status != BookingOfferStatus.PENDING) {
            throw new IllegalStateException(
                    "Offer has already been resolved"
            );
        }

        if (now == null || now.isBefore(offeredAt)) {
            throw new IllegalArgumentException(
                    "Invalid resolution time"
            );
        }

        status = newStatus;
        resolvedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public UUID getAmbulanceId() {
        return ambulanceId;
    }

    public int getBroadcastRound() {
        return broadcastRound;
    }

    public BigDecimal getDistanceFromPickupKm() {
        return distanceFromPickupKm;
    }

    public BookingOfferStatus getStatus() {
        return status;
    }

    public Instant getOfferedAt() {
        return offeredAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
