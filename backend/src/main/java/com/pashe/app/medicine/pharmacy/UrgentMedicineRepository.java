
package com.pashe.app.medicine.pharmacy;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.UrgentMedicineDtos.*;

@Repository
class UrgentMedicineRepository {
    record RequestRow(UUID id, UUID patient, UUID prescription, BigDecimal latitude, BigDecimal longitude, Status status,
                      OffsetDateTime created, OffsetDateTime expires, int radius, OffsetDateTime nextRound,
                      UUID pharmacy, OffsetDateTime holdUntil, OffsetDateTime collectedAt) {}
    record Invite(UUID pharmacy, BigDecimal distance, OffsetDateTime repliedAt) {}
    record Contact(String name, String phone) {}
    record Availability(String state, BigDecimal priceOverride, OffsetDateTime updatedAt) {}

    private final JdbcTemplate db;

    UrgentMedicineRepository(JdbcTemplate db) { this.db = db; }

    Optional<RequestRow> find(UUID id, boolean lock) {
        return db.query("SELECT * FROM medicine_urgent_requests WHERE id = ?" + (lock ? " FOR UPDATE" : ""),
            this::mapRequest, id).stream().findFirst();
    }

    List<RequestRow> owned(UUID patient) {
        return db.query("""
            SELECT * FROM medicine_urgent_requests WHERE patient_id = ?
            ORDER BY created_at DESC, id LIMIT 20
            """, this::mapRequest, patient);
    }

    List<RequestRow> inbox(UUID pharmacy, OffsetDateTime now) {
        return db.query("""
            SELECT r.* FROM medicine_urgent_invites i JOIN medicine_urgent_requests r ON r.id = i.request_id
            WHERE i.pharmacy_id = ? AND ((r.status = 'OPEN' AND r.expires_at > ?)
                OR (r.pharmacy_id = i.pharmacy_id AND (r.status = 'COLLECTED'
                    OR (r.status = 'RESERVED' AND r.hold_until > ?))))
            ORDER BY r.created_at DESC, r.id LIMIT 30
            """, this::mapRequest, pharmacy, now, now);
    }

    List<UUID> due(OffsetDateTime time) {
        return db.query("""
            SELECT id FROM medicine_urgent_requests
            WHERE (status = 'OPEN' AND (expires_at <= ? OR next_round_at <= ?))
               OR (status = 'RESERVED' AND hold_until <= ?)
            ORDER BY COALESCE(LEAST(next_round_at, hold_until), expires_at) LIMIT 100
            """, (rs, row) -> rs.getObject(1, UUID.class), time, time, time);
    }

    int recentRequests(UUID patient, OffsetDateTime after) {
        return db.queryForObject("""
            SELECT count(*) FROM medicine_urgent_requests WHERE patient_id = ? AND created_at >= ?
            """, Integer.class, patient, after);
    }

    boolean patientCanRequest(UUID patient, OffsetDateTime since) {
        return !Boolean.TRUE.equals(db.queryForObject("""
            SELECT (SELECT count(*) FROM medicine_urgent_requests
                WHERE patient_id = ? AND status = 'EXPIRED' AND pharmacy_id IS NOT NULL AND hold_until >= ?) >= 3
            """, Boolean.class, patient, since));
    }

    void create(UUID patient, Create input, OffsetDateTime now) {
        db.update("""
            INSERT INTO medicine_urgent_requests (id, patient_id, prescription_id, latitude, longitude,
                status, created_at, expires_at, radius_km, next_round_at)
            VALUES (?, ?, ?, ?, ?, 'OPEN', ?, ?, 2, ?)
            """, input.eventId(), patient, input.prescriptionId(), input.latitude(), input.longitude(),
            now, now.plusMinutes(30), now.plusMinutes(3));
    }

    void line(UUID request, UUID patient, UUID medicine, int quantity, boolean alternative, UUID refill) {
        db.update("""
            INSERT INTO medicine_urgent_lines (request_id, patient_id, medicine_id, quantity,
                allow_alternative, user_medicine_id) VALUES (?, ?, ?, ?, ?, ?)
            """, request, patient, medicine, quantity, alternative, refill);
    }

    boolean allowAlternative(UUID request, UUID medicine) {
        return db.update("""
            UPDATE medicine_urgent_lines SET allow_alternative = TRUE
            WHERE request_id = ? AND medicine_id = ? AND NOT allow_alternative
            """, request, medicine) == 1;
    }

    List<Line> lines(UUID request) {
        return db.query("""
            SELECT l.*, c.brand_name, c.active AND NOT c.do_not_substitute AND NOT c.controlled_medicine AS alternative_eligible
            FROM medicine_urgent_lines l JOIN medicine_catalog c ON c.id = l.medicine_id
            WHERE request_id = ? ORDER BY c.brand_name, l.medicine_id
            """, (rs, row) -> new Line(rs.getObject("medicine_id", UUID.class), rs.getString("brand_name"),
            rs.getInt("quantity"), rs.getBoolean("allow_alternative"), rs.getBoolean("alternative_eligible"),
            rs.getObject("user_medicine_id", UUID.class)),
            request);
    }

    List<Invite> invites(UUID request) {
        return db.query("""
            SELECT pharmacy_id, distance_km, replied_at FROM medicine_urgent_invites
            WHERE request_id = ? ORDER BY distance_km, pharmacy_id
            """, (rs, row) -> new Invite(rs.getObject(1, UUID.class), rs.getBigDecimal(2),
            rs.getObject(3, OffsetDateTime.class)), request);
    }

    Optional<Invite> invite(UUID request, UUID shop) {
        return db.query("""
            SELECT pharmacy_id, distance_km, replied_at FROM medicine_urgent_invites
            WHERE request_id = ? AND pharmacy_id = ?
            """, (rs, row) -> new Invite(rs.getObject(1, UUID.class), rs.getBigDecimal(2),
            rs.getObject(3, OffsetDateTime.class)), request, shop).stream().findFirst();
    }

    void invite(UUID request, UUID shop, BigDecimal distance, OffsetDateTime now) {
        db.update("""
            INSERT INTO medicine_urgent_invites (request_id, pharmacy_id, distance_km, invited_at)
            VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING
            """, request, shop, distance, now);
    }

    Optional<Availability> availability(UUID shop, UUID medicine) {
        return db.query("""
            SELECT status, price_override, updated_at FROM medicine_pharmacy_stock WHERE pharmacy_id = ? AND medicine_id = ?
            """, (rs, row) -> new Availability(rs.getString(1), rs.getBigDecimal(2),
            rs.getObject(3, OffsetDateTime.class)), shop, medicine).stream().findFirst();
    }

    void reportedStock(UUID shop, UUID medicine, String state, OffsetDateTime now) {
        db.update("""
            INSERT INTO medicine_pharmacy_stock (pharmacy_id, medicine_id, status, updated_at) VALUES (?, ?, ?, ?)
            ON CONFLICT (pharmacy_id, medicine_id) DO UPDATE SET status = EXCLUDED.status,
                updated_at = EXCLUDED.updated_at
            """, shop, medicine, state, now);
    }

    boolean positiveReply(UUID request, boolean demo) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM medicine_urgent_replies r
                JOIN medicine_pharmacies p ON p.id = r.pharmacy_id AND p.status = 'APPROVED'
                JOIN users u ON u.id = p.owner_id AND u.enabled AND u.email_verified
                WHERE r.request_id = ? AND r.quantity > 0 AND p.phone_verified_at IS NOT NULL
                AND (p.phone_verification_mode = 'SMS' OR (? AND p.phone_verification_mode = 'DEMO')))
            """, Boolean.class, request, demo));
    }

    List<Offer> offers(UUID request, UUID shop) {
        return db.query("""
            SELECT r.*, c.brand_name FROM medicine_urgent_replies r
            LEFT JOIN medicine_catalog c ON c.id = r.offered_id
            WHERE r.request_id = ? AND r.pharmacy_id = ? ORDER BY r.requested_id
            """, (rs, row) -> new Offer(rs.getObject("requested_id", UUID.class), rs.getObject("offered_id", UUID.class),
            rs.getString("brand_name"), rs.getInt("quantity"), rs.getBigDecimal("estimated_price")), request, shop);
    }

    void reply(UUID request, UUID shop, List<Offer> offers, OffsetDateTime now) {
        db.update("DELETE FROM medicine_urgent_replies WHERE request_id = ? AND pharmacy_id = ?", request, shop);
        db.batchUpdate("""
            INSERT INTO medicine_urgent_replies (request_id, pharmacy_id, requested_id, offered_id, quantity, estimated_price)
            VALUES (?, ?, ?, ?, ?, ?)
            """, offers.stream().map(item -> new Object[] { request, shop, item.requestedId(), item.offeredId(),
                item.quantity(), item.estimatedUnitPrice() }).toList());
        db.update("UPDATE medicine_urgent_invites SET replied_at = ? WHERE request_id = ? AND pharmacy_id = ?",
            now, request, shop);
    }

    BigDecimal replyPercentage(UUID shop, OffsetDateTime after) {
        return db.queryForObject("""
            SELECT count(*), count(replied_at) FROM medicine_urgent_invites WHERE pharmacy_id = ? AND invited_at >= ?
            """, (rs, row) -> rs.getInt(1) == 0 ? null : BigDecimal.valueOf(100L * rs.getInt(2))
                .divide(BigDecimal.valueOf(rs.getInt(1)), 0, RoundingMode.HALF_UP), shop, after);
    }

    boolean unavailableForHold(UUID shop, UUID medicine, OffsetDateTime replied, OffsetDateTime now) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM medicine_urgent_holds WHERE pharmacy_id = ? AND medicine_id = ?
                AND ((released_at IS NULL AND until_at > ?) OR collected_at >= ?))
            """, Boolean.class, shop, medicine, now, replied));
    }

    void reserve(UUID request, UUID pharmacy, List<UUID> medicines, OffsetDateTime until) {
        db.update("""
            UPDATE medicine_urgent_requests SET status = 'RESERVED', pharmacy_id = ?, hold_until = ?, next_round_at = NULL
            WHERE id = ?
            """, pharmacy, until, request);
        db.batchUpdate("""
            INSERT INTO medicine_urgent_holds (request_id, pharmacy_id, medicine_id, until_at) VALUES (?, ?, ?, ?)
            """, medicines.stream().map(medicine -> new Object[] { request, pharmacy, medicine, until }).toList());
    }

    void finishHold(UUID request, OffsetDateTime now, boolean collected) {
        db.update("""
            UPDATE medicine_urgent_holds SET released_at = ?, collected_at = CASE WHEN ? THEN ? ELSE NULL END
            WHERE request_id = ? AND released_at IS NULL
            """, now, collected, now, request);
    }

    void round(UUID request, int radius, OffsetDateTime next) {
        db.update("UPDATE medicine_urgent_requests SET radius_km = ?, next_round_at = ? WHERE id = ?", radius, next, request);
    }

    void state(UUID request, Status status, OffsetDateTime collected) {
        db.update("""
            UPDATE medicine_urgent_requests SET status = ?, next_round_at = NULL, collected_at = COALESCE(?, collected_at)
            WHERE id = ?
            """, status.name(), collected, request);
    }

    void purchase(UUID request, UUID line, int quantity, boolean restocked) {
        db.update("INSERT INTO medicine_urgent_purchases VALUES (?, ?, ?, ?)", request, line, quantity, restocked);
    }

    List<Pickup> purchases(UUID request) {
        return db.query("""
            SELECT requested_id, quantity, restocked FROM medicine_urgent_purchases WHERE request_id = ? ORDER BY requested_id
            """, (rs, row) -> new Pickup(rs.getObject(1, UUID.class), rs.getInt(2), rs.getBoolean(3)), request);
    }

    Contact contact(UUID patient) {
        return db.queryForObject("SELECT full_name, phone_number FROM users WHERE id = ?",
            (rs, row) -> new Contact(rs.getString(1), rs.getString(2)), patient);
    }

    private RequestRow mapRequest(ResultSet rs, int row) throws SQLException {
        return new RequestRow(rs.getObject("id", UUID.class), rs.getObject("patient_id", UUID.class),
            rs.getObject("prescription_id", UUID.class), rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
            Status.valueOf(rs.getString("status")), rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("expires_at", OffsetDateTime.class), rs.getInt("radius_km"),
            rs.getObject("next_round_at", OffsetDateTime.class), rs.getObject("pharmacy_id", UUID.class),
            rs.getObject("hold_until", OffsetDateTime.class), rs.getObject("collected_at", OffsetDateTime.class));
    }
}
