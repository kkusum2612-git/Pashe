package com.pashe.app.ambulance.history;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class HistoryRepository {
    private final JdbcTemplate db;

    HistoryRepository(JdbcTemplate db) {
        this.db = db;
    }

    Optional<Trip> completed(UUID id, UUID user) {
        return db.query("""
                SELECT completed_at, distance_km, base_fare, rate_per_km,
                       distance_charge, total_fare, currency, trip_rating
                FROM ambulance_bookings
                WHERE id = ? AND requester_id = ? AND status = 'COMPLETED'
                """, (row, index) -> new Trip(id, row.getTimestamp(1).toInstant(),
                row.getBigDecimal(2), row.getBigDecimal(3), row.getBigDecimal(4),
                row.getBigDecimal(5), row.getBigDecimal(6), row.getString(7),
                row.getObject(8, Integer.class)), id, user).stream().findFirst();
    }

    // Two tabs may submit at once. Only the first write can match.
    boolean rate(UUID id, UUID user, int stars) {
        return db.update("""
                UPDATE ambulance_bookings SET trip_rating = ?
                WHERE id = ? AND requester_id = ? AND status = 'COMPLETED'
                  AND trip_rating IS NULL
                """, stars, id, user) == 1;
    }
}
