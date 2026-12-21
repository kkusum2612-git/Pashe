package com.pashe.app.blood.donor;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DonorProfileRepository {

    private final JdbcTemplate db;

    public DonorProfileRepository(JdbcTemplate db) {
        this.db = db;
    }

    private DonorProfile mapRow(ResultSet rs)
            throws SQLException {

        return new DonorProfile(
            rs.getObject("user_id", UUID.class),
            rs.getString("blood_group"),
            rs.getString("area"),
            rs.getObject("last_donation_date", LocalDate.class),
            rs.getBoolean("available"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("updated_at", OffsetDateTime.class),
            rs.getObject("latitude", Double.class),
            rs.getObject("longitude", Double.class)
        );
    }

    public Optional<DonorProfile> findByUserId(UUID userId) {
        return db.query(
            "SELECT * FROM blood_donor_profiles WHERE user_id = ?",
            (rs, rowNum) -> mapRow(rs),
            userId
        ).stream().findFirst();
    }

    /** Lock a donor profile while rechecking eligibility for a response. */
    public Optional<DonorProfile> lockForMatchingResponse(UUID userId) {
        return db.query("SELECT * FROM blood_donor_profiles WHERE user_id = ? FOR UPDATE",
                (rs, rowNum) -> mapRow(rs), userId).stream().findFirst();
    }

    /** Internal candidate lookup; callers must apply compatibility and distance rules. */
    public List<DonorProfile> findAvailableForMatching(LocalDate lastDonationCutoff) {
        return db.query("""
            SELECT * FROM blood_donor_profiles
            WHERE available = TRUE
              AND latitude IS NOT NULL AND longitude IS NOT NULL
              AND (last_donation_date IS NULL OR last_donation_date <= ?)
            """, (rs, rowNum) -> mapRow(rs), lastDonationCutoff);
    }

    /** Preserve confirmed history even if a profile edit races with confirmation. */
    public void recordConfirmedDonation(UUID donorId, LocalDate date) {
        int updated = db.update("""
            UPDATE blood_donor_profiles
            SET last_confirmed_donation_date = GREATEST(last_confirmed_donation_date, ?),
                last_donation_date = GREATEST(last_donation_date, ?), updated_at = clock_timestamp()
            WHERE user_id = ?
            """, date, date, donorId);
        if (updated != 1) throw new IllegalStateException("Donor profile missing during confirmation");
    }

    /** Update only an existing donor, preserving enrollment, location and history. */
    public void syncBloodGroup(UUID userId, String bloodGroup) {
        db.update("""
            UPDATE blood_donor_profiles SET blood_group = ?,
                available = CASE WHEN ? = 'UNKNOWN' THEN FALSE ELSE available END,
                updated_at = clock_timestamp()
            WHERE user_id = ? AND blood_group <> ?
            """, bloodGroup, bloodGroup, userId, bloodGroup);
    }

    public DonorProfile save(
            UUID userId,
            DonorProfileRequest request) {

        return db.queryForObject("""
            INSERT INTO blood_donor_profiles (
                user_id,
                blood_group,
                area,
                last_donation_date,
                available,
                latitude,
                longitude
            )
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (user_id)
            DO UPDATE SET
                blood_group = EXCLUDED.blood_group,
                area = EXCLUDED.area,
                last_donation_date = GREATEST(EXCLUDED.last_donation_date, blood_donor_profiles.last_confirmed_donation_date),
                available = EXCLUDED.available,
                latitude = EXCLUDED.latitude,
                longitude = EXCLUDED.longitude,
                updated_at = CURRENT_TIMESTAMP
            RETURNING *
            """,
            (rs, rowNum) -> mapRow(rs),
            userId,
            request.bloodGroup(),
            request.area().strip(),
            request.lastDonationDate(),
            request.available(),
            request.latitude(),
            request.longitude()
        );
    }
}