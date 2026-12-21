package com.pashe.app.blood.request;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BloodRequestRepository {

    private final JdbcTemplate db;

    public BloodRequestRepository(JdbcTemplate db) {
        this.db = db;
    }

    private BloodRequest mapRow(ResultSet rs)
            throws SQLException {

        return new BloodRequest(
            rs.getObject("id", UUID.class),
            rs.getObject("requester_user_id", UUID.class),
            rs.getString("blood_group"),
            rs.getInt("required_units"),
            rs.getString("hospital_name"),
            rs.getString("urgency"),
            rs.getObject("expires_at", OffsetDateTime.class),
            rs.getInt("accepted_donors_count"),
            rs.getInt("confirmed_units"),
            rs.getString("status"),
            rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("updated_at", OffsetDateTime.class),
            rs.getObject("hospital_latitude", Double.class),
            rs.getObject("hospital_longitude", Double.class),
            rs.getString("hospital_address")
        );
    }

    public BloodRequest create(
            UUID userId,
            BloodRequestCreateRequest request) {

        UUID requestId = UUID.randomUUID();
        String address = request.hospitalAddress();
        address = address == null || address.isBlank() ? null : address.strip();

        return db.queryForObject("""
            INSERT INTO blood_requests (
                id,
                requester_user_id,
                blood_group,
                required_units,
                hospital_name,
                urgency,
                expires_at,
                hospital_latitude,
                hospital_longitude,
                hospital_address
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            RETURNING *
            """,
            (rs, rowNum) -> mapRow(rs),
            requestId,
            userId,
            request.bloodGroup(),
            request.requiredUnits(),
            request.hospitalName().strip(),
            request.urgency(),
            request.expiresAt(),
            request.hospitalLatitude(),
            request.hospitalLongitude(),
            address
        );
    }

    public Optional<BloodRequest> findByIdForRequester(
            UUID requestId,
            UUID userId) {

        return db.query("""
            SELECT *
            FROM blood_requests
            WHERE id = ?
              AND requester_user_id = ?
            """,
            (rs, rowNum) -> mapRow(rs),
            requestId,
            userId
        ).stream().findFirst();
    }

    public List<BloodRequest> findByRequesterUserId(
            UUID userId) {

        return db.query("""
            SELECT *
            FROM blood_requests
            WHERE requester_user_id = ?
            ORDER BY created_at DESC, id DESC
            """,
            (rs, rowNum) -> mapRow(rs),
            userId
        );
    }

    /** Internal matching work, not part of the requester-facing response DTO. */
    public record MatchingWork(BloodRequest request, int stage) {}

    public List<UUID> findDueMatchingRequests(OffsetDateTime now, int limit) {
        return db.query("""
            SELECT id FROM blood_requests
            WHERE status = 'ACTIVE' AND expires_at > ?
              AND hospital_latitude IS NOT NULL AND hospital_longitude IS NOT NULL
              AND required_units > GREATEST(accepted_donors_count, confirmed_units)
              AND matching_next_search_at <= ?
            ORDER BY matching_next_search_at, id
            LIMIT ?
            """, (rs, rowNum) -> rs.getObject("id", UUID.class), now, now, limit);
    }

    /** Must be called within a transaction; rechecks the due condition after acquiring the lock. */
    public Optional<MatchingWork> lockDueMatchingRequest(UUID requestId, OffsetDateTime now) {
        return db.query("""
            SELECT * FROM blood_requests
            WHERE id = ? AND status = 'ACTIVE' AND expires_at > ?
              AND hospital_latitude IS NOT NULL AND hospital_longitude IS NOT NULL
              AND required_units > GREATEST(accepted_donors_count, confirmed_units)
              AND matching_next_search_at <= ?
            FOR UPDATE SKIP LOCKED
            """, (rs, rowNum) -> new MatchingWork(mapRow(rs), rs.getInt("matching_stage")),
            requestId, now, now).stream().findFirst();
    }

    /** Serializes donor responses with search expansion and request status changes. */
    public Optional<BloodRequest> lockForMatchingResponse(UUID requestId) {
        return db.query("SELECT * FROM blood_requests WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> mapRow(rs), requestId).stream().findFirst();
    }

    /** Called in the same transaction as the alert response; never confirms a donation. */
    public boolean incrementAcceptedDonors(UUID requestId) {
        return db.update("""
            UPDATE blood_requests
            SET accepted_donors_count = accepted_donors_count + 1, updated_at = clock_timestamp()
            WHERE id = ? AND status = 'ACTIVE' AND expires_at > clock_timestamp()
              AND required_units > GREATEST(accepted_donors_count, confirmed_units)
            """, requestId) == 1;
    }

    /** Called under the request lock in the donation confirmation transaction. */
    public boolean incrementConfirmedUnits(UUID requestId) {
        return db.update("""
            UPDATE blood_requests SET confirmed_units = confirmed_units + 1,
                status = CASE WHEN confirmed_units + 1 >= required_units THEN 'FULFILLED' ELSE status END,
                updated_at = clock_timestamp()
            WHERE id = ? AND status = 'ACTIVE' AND expires_at > clock_timestamp()
                AND confirmed_units < required_units AND confirmed_units < accepted_donors_count
            """, requestId) == 1;
    }

    public void scheduleNextMatchingSearch(UUID requestId, int stage, OffsetDateTime nextSearchAt) {
        db.update("""
            UPDATE blood_requests SET matching_stage = ?, matching_next_search_at = ?
            WHERE id = ?
            """, stage, nextSearchAt, requestId);
    }

    public int fulfillCompletedRequests() {
        return db.update("""
            UPDATE blood_requests
            SET status = 'FULFILLED',
                updated_at = CURRENT_TIMESTAMP
            WHERE status = 'ACTIVE'
              AND expires_at > CURRENT_TIMESTAMP
              AND confirmed_units >= required_units
            """);
    }
    public int expireOverdueRequests() {

        return db.update("""
            UPDATE blood_requests
            SET status = 'EXPIRED',
                updated_at = CURRENT_TIMESTAMP
            WHERE status = 'ACTIVE'
              AND expires_at <= CURRENT_TIMESTAMP
            """);
    }
}