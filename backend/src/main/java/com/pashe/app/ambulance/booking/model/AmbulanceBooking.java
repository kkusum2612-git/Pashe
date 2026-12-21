
package com.pashe.app.ambulance.booking.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "ambulance_bookings")
public class AmbulanceBooking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "requester_id", nullable = false)
    private UUID requesterId;

    @Column(name = "assigned_ambulance_id")
    private UUID assignedAmbulanceId;

    @Column(name = "assigned_operator_id")
    private UUID assignedOperatorId;

    // Pickup location

    @Column(name = "pickup_address",
            nullable = false, columnDefinition = "TEXT")
    private String pickupAddress;

    @Column(name = "pickup_latitude",
            nullable = false, precision = 10, scale = 7)
    private BigDecimal pickupLatitude;

    @Column(name = "pickup_longitude",
            nullable = false, precision = 10, scale = 7)
    private BigDecimal pickupLongitude;

    // Destination location

    @Column(name = "destination_address",
            nullable = false, columnDefinition = "TEXT")
    private String destinationAddress;

    @Column(name = "destination_latitude",
            nullable = false, precision = 10, scale = 7)
    private BigDecimal destinationLatitude;

    @Column(name = "destination_longitude",
            nullable = false, precision = 10, scale = 7)
    private BigDecimal destinationLongitude;

    // Fare snapshot

    @Column(name = "distance_km",
            nullable = false, precision = 12, scale = 3)
    private BigDecimal distanceKm;

    @Column(name = "base_fare",
            nullable = false, precision = 14, scale = 2)
    private BigDecimal baseFare;

    @Column(name = "rate_per_km",
            nullable = false, precision = 14, scale = 2)
    private BigDecimal ratePerKm;

    @Column(name = "distance_charge",
            nullable = false, precision = 14, scale = 2)
    private BigDecimal distanceCharge;

    @Column(name = "total_fare",
            nullable = false, precision = 14, scale = 2)
    private BigDecimal totalFare;

    @Column(nullable = false, length = 3)
    private String currency;

    // Booking status

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    // Broadcast information

    @Column(name = "broadcast_round", nullable = false)
    private int broadcastRound;

    @Column(name = "search_radius_km",
            nullable = false, precision = 8, scale = 2)
    private BigDecimal searchRadiusKm;

    @Column(name = "next_broadcast_at")
    private Instant nextBroadcastAt;

    // Trip timestamps

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason",
            columnDefinition = "TEXT")
    private String cancellationReason;

    @Column(name = "created_at",
            nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AmbulanceBooking() {
    }

    public AmbulanceBooking(
            UUID requesterId,
            String pickupAddress,
            BigDecimal pickupLatitude,
            BigDecimal pickupLongitude,
            String destinationAddress,
            BigDecimal destinationLatitude,
            BigDecimal destinationLongitude,
            BigDecimal distanceKm,
            BigDecimal baseFare,
            BigDecimal ratePerKm,
            BigDecimal distanceCharge,
            BigDecimal totalFare,
            String currency,
            BigDecimal searchRadiusKm,
            Instant nextBroadcastAt
    ) {
        this.requesterId = Objects.requireNonNull(requesterId);

        this.pickupAddress = pickupAddress;
        this.pickupLatitude = pickupLatitude;
        this.pickupLongitude = pickupLongitude;

        this.destinationAddress = destinationAddress;
        this.destinationLatitude = destinationLatitude;
        this.destinationLongitude = destinationLongitude;

        this.distanceKm = distanceKm;
        this.baseFare = baseFare;
        this.ratePerKm = ratePerKm;
        this.distanceCharge = distanceCharge;
        this.totalFare = totalFare;
        this.currency = currency;

        this.status = BookingStatus.SEARCHING;
        this.broadcastRound = 1;
        this.searchRadiusKm = searchRadiusKm;
        this.nextBroadcastAt =
                Objects.requireNonNull(nextBroadcastAt);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    // Booking lifecycle methods

    public void assign(
            UUID ambulanceId,
            UUID operatorId,
            Instant now
    ) {
        requireStatus(BookingStatus.SEARCHING);

        Objects.requireNonNull(ambulanceId);
        Objects.requireNonNull(operatorId);
        Objects.requireNonNull(now);

        if (!now.isBefore(nextBroadcastAt)) {
            throw new IllegalStateException(
                    "Current broadcast round has expired"
            );
        }

        assignedAmbulanceId = ambulanceId;
        assignedOperatorId = operatorId;
        assignedAt = now;

        status = BookingStatus.ASSIGNED;
        nextBroadcastAt = null;
    }

    public void markArrived() {
        requireStatus(BookingStatus.ASSIGNED);

        status = BookingStatus.ARRIVED;
        arrivedAt = Instant.now();
    }

    public void startTrip() {
        requireStatus(BookingStatus.ARRIVED);

        status = BookingStatus.IN_PROGRESS;
        startedAt = Instant.now();
    }

    public void completeTrip() {
        requireStatus(BookingStatus.IN_PROGRESS);

        status = BookingStatus.COMPLETED;
        completedAt = Instant.now();
    }

    public void cancel(String reason) {
        if (status != BookingStatus.SEARCHING
                && status != BookingStatus.ASSIGNED
                && status != BookingStatus.ARRIVED) {
            throw new IllegalStateException(
                    "Booking cannot be cancelled at this stage"
            );
        }

        status = BookingStatus.CANCELLED;
        cancellationReason = reason;
        cancelledAt = Instant.now();
        nextBroadcastAt = null;
    }

    public void rebroadcast(
            BigDecimal radiusKm,
            Instant nextDeadline,
            Instant now
    ) {
        requireStatus(BookingStatus.SEARCHING);

        Objects.requireNonNull(radiusKm);
        Objects.requireNonNull(nextDeadline);
        Objects.requireNonNull(now);

        if (now.isBefore(nextBroadcastAt)) {
            throw new IllegalStateException(
                    "Current broadcast round is still active"
            );
        }

        if (radiusKm.compareTo(searchRadiusKm) <= 0
                || !nextDeadline.isAfter(now)) {
            throw new IllegalArgumentException(
                    "Invalid rebroadcast configuration"
            );
        }

        broadcastRound++;
        searchRadiusKm = radiusKm;
        nextBroadcastAt = nextDeadline;
    }

    public void expire(Instant now) {
        requireStatus(BookingStatus.SEARCHING);

        if (now.isBefore(nextBroadcastAt)) {
            throw new IllegalStateException(
                    "Current broadcast round is still active"
            );
        }

        status = BookingStatus.EXPIRED;
        nextBroadcastAt = null;
    }

    private void requireStatus(BookingStatus expected) {
        if (status != expected) {
            throw new IllegalStateException(
                    "Expected status " + expected
                            + " but found " + status
            );
        }
    }

    // Getters

    public UUID getId() {
        return id;
    }

    public UUID getRequesterId() {
        return requesterId;
    }

    public UUID getAssignedAmbulanceId() {
        return assignedAmbulanceId;
    }

    public UUID getAssignedOperatorId() {
        return assignedOperatorId;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    public BigDecimal getPickupLatitude() {
        return pickupLatitude;
    }

    public BigDecimal getPickupLongitude() {
        return pickupLongitude;
    }

    public String getDestinationAddress() {
        return destinationAddress;
    }

    public BigDecimal getDestinationLatitude() {
        return destinationLatitude;
    }

    public BigDecimal getDestinationLongitude() {
        return destinationLongitude;
    }

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public BigDecimal getBaseFare() {
        return baseFare;
    }

    public BigDecimal getRatePerKm() {
        return ratePerKm;
    }

    public BigDecimal getDistanceCharge() {
        return distanceCharge;
    }

    public BigDecimal getTotalFare() {
        return totalFare;
    }

    public String getCurrency() {
        return currency;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public int getBroadcastRound() {
        return broadcastRound;
    }

    public BigDecimal getSearchRadiusKm() {
        return searchRadiusKm;
    }

    public Instant getNextBroadcastAt() {
        return nextBroadcastAt;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getArrivedAt() {
        return arrivedAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
