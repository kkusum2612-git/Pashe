package com.pashe.app.ambulance.tracking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class TrackingRepository {
    private final JdbcTemplate db;
    private static final String ACTIVE = " b.status IN ('ASSIGNED','ARRIVED','IN_PROGRESS') ";

    TrackingRepository(JdbcTemplate db) {
        this.db = db;
    }

    record Trip(UUID id, String status, String pickup, boolean requester, boolean driver, boolean shared) {}
    record Fix(String status, Double latitude, Double longitude, Instant updated,
               double targetLat, double targetLon) {}

    List<Trip> trips(UUID user) {
        return db.query("""
                SELECT b.id, b.status, b.pickup_address, b.requester_id = ?,
                       b.assigned_operator_id = ?, COALESCE(t.expires_at > now(), false)
                FROM ambulance_bookings b
                LEFT JOIN ambulance_tracking_links t ON t.booking_id = b.id
                WHERE (b.requester_id = ? OR b.assigned_operator_id = ?) AND
                """ + ACTIVE + " ORDER BY b.created_at DESC",
                (rs, i) -> new Trip(rs.getObject(1, UUID.class), rs.getString(2),
                        rs.getString(3), rs.getBoolean(4), rs.getBoolean(5), rs.getBoolean(6)),
                user, user, user, user);
    }

    boolean issue(UUID id, UUID user, String hash) {
        return db.update("""
                INSERT INTO ambulance_tracking_links (booking_id, token_hash, expires_at)
                SELECT b.id, ?, now() + interval '4 hours' FROM ambulance_bookings b
                WHERE b.id = ? AND b.requester_id = ? AND
                """ + ACTIVE + """
                ON CONFLICT (booking_id) DO UPDATE
                SET token_hash = excluded.token_hash, expires_at = excluded.expires_at
                """, hash, id, user) == 1;
    }

    boolean revoke(UUID id, UUID user) {
        return db.update("""
                DELETE FROM ambulance_tracking_links t USING ambulance_bookings b
                WHERE t.booking_id = b.id AND b.id = ? AND b.requester_id = ?
                """, id, user) == 1;
    }

    boolean locate(UUID id, UUID user, double lat, double lon) {
        return db.update("""
                INSERT INTO ambulance_locations (ambulance_id, latitude, longitude, updated_at)
                SELECT b.assigned_ambulance_id, ?, ?, now() FROM ambulance_bookings b
                WHERE b.id = ? AND b.assigned_operator_id = ? AND
                """ + ACTIVE + """
                FOR UPDATE OF b
                ON CONFLICT (ambulance_id) DO UPDATE
                SET latitude = excluded.latitude, longitude = excluded.longitude, updated_at = excluded.updated_at
                """, lat, lon, id, user) == 1;
    }

    Optional<Fix> read(String hash) {
        return db.query("""
                SELECT b.status, l.latitude, l.longitude, l.updated_at,
                    CASE WHEN b.status='IN_PROGRESS' THEN b.destination_latitude ELSE b.pickup_latitude END,
                    CASE WHEN b.status='IN_PROGRESS' THEN b.destination_longitude ELSE b.pickup_longitude END
                FROM ambulance_tracking_links t
                JOIN ambulance_bookings b ON t.booking_id = b.id
                LEFT JOIN ambulance_locations l ON l.ambulance_id = b.assigned_ambulance_id
                    AND l.updated_at >= COALESCE(b.assigned_at, b.created_at)
                    AND l.updated_at >= now() - interval '90 seconds'
                WHERE t.token_hash = ? AND t.expires_at > now() AND
                """ + ACTIVE, (rs, i) -> {
                    var time = rs.getTimestamp(4);
                    return new Fix(rs.getString(1), time == null ? null : rs.getDouble(2),
                            time == null ? null : rs.getDouble(3), time == null ? null : time.toInstant(),
                            rs.getDouble(5), rs.getDouble(6));
                }, hash).stream().findFirst();
    }
}
