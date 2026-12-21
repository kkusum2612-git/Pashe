
package com.pashe.app.medicine.tracking;

import com.pashe.app.medicine.schedule.MedicineScheduleRules.Slot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.pashe.app.medicine.tracking.MedicineTrackingDtos.*;

@Repository
class MedicineTrackingRepository {
    private static final String SELECT_LOG = """
        SELECT dl.*, COALESCE(mc.brand_name, um.custom_medicine_name) AS medicine_name, um.dose_unit
        FROM medicine_dose_logs dl
        JOIN user_medicines um ON um.user_id = dl.user_id AND um.id = dl.user_medicine_id
        LEFT JOIN medicine_catalog mc ON mc.id = um.medicine_id
        """;

    private final JdbcTemplate db;

    MedicineTrackingRepository(JdbcTemplate db) {
        this.db = db;
    }

    Optional<DoseLog> find(UUID userId, UUID eventId) {
        return db.query(SELECT_LOG + " WHERE dl.user_id = ? AND dl.event_id = ?",
            this::mapLog, userId, eventId).stream().findFirst();
    }

    Optional<DoseLog> findScheduled(UUID userId, UUID medicineId, LocalDate date, Slot slot) {
        return db.query(SELECT_LOG + """
            WHERE dl.user_id = ? AND dl.user_medicine_id = ? AND dl.log_date = ? AND dl.slot = ?
            """, this::mapLog, userId, medicineId, date, slot.name()).stream().findFirst();
    }

    List<DoseLog> history(UUID userId, LocalDate date) {
        return db.query(SELECT_LOG + """
            WHERE dl.user_id = ? AND dl.log_date = ? ORDER BY dl.recorded_at DESC, dl.event_id
            """, this::mapLog, userId, date);
    }

    List<DoseLog> scheduledHistory(UUID userId, LocalDate first, LocalDate last) {
        return db.query(SELECT_LOG + """
            WHERE dl.user_id = ? AND dl.log_date BETWEEN ? AND ? AND dl.slot IS NOT NULL
            """, this::mapLog, userId, first, last);
    }

    int graceMinutes(UUID userId, UUID medicineId) {
        return db.queryForObject("""
            SELECT alert_grace_minutes FROM user_medicines WHERE user_id = ? AND id = ?
            """, Integer.class, userId, medicineId);
    }

    boolean saveGrace(UUID userId, UUID medicineId, int minutes) {
        return db.update("""
            UPDATE user_medicines SET alert_grace_minutes = ? WHERE user_id = ? AND id = ?
            """, minutes, userId, medicineId) == 1;
    }

    boolean insertLog(UUID userId, DoseLog log) {
        return db.update("""
            INSERT INTO medicine_dose_logs (user_id, event_id, user_medicine_id, log_date, slot,
                outcome, skip_reason, scheduled_at, recorded_at, quantity, logged_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
            """, userId, log.eventId(), log.medicineId(), log.date(), name(log.slot()),
            log.outcome().name(), name(log.skipReason()), log.scheduledAt(), log.recordedAt(),
            log.quantity(), log.loggedBy()) == 1;
    }

    boolean insertStock(UUID userId, UUID medicineId, AddStock stock, OffsetDateTime recordedAt) {
        return db.update("""
            INSERT INTO medicine_stock_additions (user_id, event_id, user_medicine_id, quantity, created_at)
            VALUES (?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
            """, userId, stock.eventId(), medicineId, stock.quantity(), recordedAt) == 1;
    }

    boolean hasRefillAtOrAfter(UUID userId, UUID medicineId, OffsetDateTime recordedAt) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM medicine_stock_additions
            WHERE user_id = ? AND user_medicine_id = ? AND created_at >= ?)
            """, Boolean.class, userId, medicineId, recordedAt));
    }

    boolean sameStockAddition(UUID userId, UUID medicineId, AddStock stock) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1 FROM medicine_stock_additions
            WHERE user_id = ? AND event_id = ? AND user_medicine_id = ? AND quantity = ?)
            """, Boolean.class, userId, stock.eventId(), medicineId, stock.quantity()));
    }

    void updateStock(UUID userId, UUID medicineId, BigDecimal remaining) {
        db.update("""
            UPDATE user_medicines SET remaining_quantity = ?, updated_at = CURRENT_TIMESTAMP
            WHERE user_id = ? AND id = ?
            """, remaining, userId, medicineId);
    }

    private DoseLog mapLog(ResultSet rs, int row) throws SQLException {
        String slot = rs.getString("slot");
        String reason = rs.getString("skip_reason");
        return new DoseLog(rs.getObject("event_id", UUID.class), rs.getObject("user_medicine_id", UUID.class),
            rs.getString("medicine_name"), rs.getObject("log_date", LocalDate.class),
            slot == null ? null : Slot.valueOf(slot), Outcome.valueOf(rs.getString("outcome")),
            reason == null ? null : SkipReason.valueOf(reason), rs.getObject("scheduled_at", OffsetDateTime.class),
            rs.getObject("recorded_at", OffsetDateTime.class), rs.getBigDecimal("quantity"),
            rs.getString("dose_unit"), rs.getObject("logged_by", UUID.class));
    }

    private String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
