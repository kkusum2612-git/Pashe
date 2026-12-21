
package com.pashe.app.ambulance.booking.model;

import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "ambulance_booking_equipment")
public class AmbulanceBookingEquipment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "booking_id", nullable = false)
    private UUID bookingId;

    @Column(name = "equipment_name",
            nullable = false, length = 100)
    private String equipmentName;

    @Column(nullable = false)
    private int quantity;

    protected AmbulanceBookingEquipment() {
    }

    public AmbulanceBookingEquipment(
            UUID bookingId,
            String equipmentName,
            int quantity
    ) {
        if (bookingId == null) {
            throw new IllegalArgumentException(
                    "Booking ID is required"
            );
        }

        if (equipmentName == null
                || equipmentName.isBlank()
                || equipmentName.trim().length() > 100) {
            throw new IllegalArgumentException(
                    "Invalid equipment name"
            );
        }

        if (quantity <= 0) {
            throw new IllegalArgumentException(
                    "Equipment quantity must be positive"
            );
        }

        this.bookingId = bookingId;
        this.equipmentName = equipmentName.trim();
        this.quantity = quantity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBookingId() {
        return bookingId;
    }

    public String getEquipmentName() {
        return equipmentName;
    }

    public int getQuantity() {
        return quantity;
    }
}
