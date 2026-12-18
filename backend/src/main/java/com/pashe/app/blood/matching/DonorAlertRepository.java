package com.pashe.app.blood.matching;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Persistent, donor-scoped in-app alerts and response state. */
@Repository
public class DonorAlertRepository {
    private final JdbcTemplate db;

    public DonorAlertRepository(JdbcTemplate db) {
        this.db = db;
    }

    // This read projection joins request metadata to a donor-owned alert; writes to requests
    // are exclusively through BloodRequestRepository.
    private static final String VIEW = """
        SELECT a.request_id, r.blood_group, r.required_units, r.hospital_name,
               CASE WHEN a.response_status = 'ACCEPTED' THEN r.hospital_address END AS hospital_address,
               CASE WHEN a.response_status IN ('PENDING', 'ACCEPTED') AND r.status = 'ACTIVE'
                          AND r.expires_at > statement_timestamp() AND r.confirmed_units < r.required_units
                    THEN r.hospital_latitude END AS hospital_latitude,
               CASE WHEN a.response_status IN ('PENDING', 'ACCEPTED') AND r.status = 'ACTIVE'
                          AND r.expires_at > statement_timestamp() AND r.confirmed_units < r.required_units
                    THEN r.hospital_longitude END AS hospital_longitude,
               r.urgency, r.expires_at, a.distance_km, a.notified_at, a.response_status, a.responded_at,
               CASE WHEN r.status = 'ACTIVE' AND r.expires_at <= clock_timestamp() THEN 'EXPIRED'
                    WHEN r.status = 'ACTIVE' AND r.confirmed_units >= r.required_units THEN 'FULFILLED'
                    ELSE r.status END AS request_status,
               (a.response_status = 'PENDING' AND r.status = 'ACTIVE'
                AND r.expires_at > clock_timestamp()
                AND r.required_units > GREATEST(r.accepted_donors_count, r.confirmed_units)) AS can_respond,
               EXISTS (SELECT 1 FROM blood_donation_records d WHERE d.request_id = a.request_id
                   AND d.donor_user_id = a.donor_user_id AND d.confirmed_at IS NOT NULL) AS donation_confirmed
        FROM blood_donor_alerts a JOIN blood_requests r ON r.id = a.request_id
        WHERE a.donor_user_id = ?
        """;

    private DonorAlertView mapView(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new DonorAlertView(rs.getObject("request_id", UUID.class), rs.getString("blood_group"),
                rs.getInt("required_units"), rs.getString("hospital_name"), rs.getString("hospital_address"),
                rs.getObject("hospital_latitude", Double.class), rs.getObject("hospital_longitude", Double.class),
                rs.getString("urgency"), rs.getObject("expires_at", OffsetDateTime.class),
                rs.getDouble("distance_km"), rs.getObject("notified_at", OffsetDateTime.class),
                rs.getString("response_status"), rs.getObject("responded_at", OffsetDateTime.class),
                rs.getString("request_status"), rs.getBoolean("can_respond"), rs.getBoolean("donation_confirmed"));
    }

    public List<DonorAlertView> findForDonor(UUID donorId) {
        return db.query(VIEW + " ORDER BY can_respond DESC, a.notified_at DESC, a.request_id", this::mapView, donorId);
    }

    public Optional<DonorAlertView> findForDonor(UUID donorId, UUID requestId) {
        return db.query(VIEW + " AND a.request_id = ?", this::mapView, donorId, requestId).stream().findFirst();
    }

    public boolean respond(UUID donorId, UUID requestId, String status, OffsetDateTime now) {
        return db.update("""
            UPDATE blood_donor_alerts SET response_status = ?, responded_at = ?
            WHERE donor_user_id = ? AND request_id = ? AND response_status = 'PENDING'
            """, status, now, donorId, requestId) == 1;
    }

    public boolean insertIfAbsent(UUID requestId, DonorMatchingEngine.Match match, OffsetDateTime now) {
        return db.update("""
            INSERT INTO blood_donor_alerts (request_id, donor_user_id, distance_km, notified_at)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (request_id, donor_user_id) DO NOTHING
            """, requestId, match.donorUserId(), match.distanceKm(), now) == 1;
    }
}
