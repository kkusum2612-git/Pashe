
package com.pashe.app.medicine.tracking;

import com.pashe.app.medicine.schedule.MedicineScheduleRules.Slot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.pashe.app.medicine.tracking.MedicineCircleDtos.*;

@Repository
class MedicineCircleRepository {
    private static final String ELIGIBLE_MEMBERS = """
        FROM care_circle_memberships m
        JOIN users patient ON patient.id = m.care_recipient_id AND patient.enabled AND patient.email_verified
        JOIN users guardian ON guardian.id = m.invitee_id AND guardian.enabled AND guardian.email_verified
        """;
    private static final String INBOX = """
        SELECT a.*, patient.full_name AS owner_name, COALESCE(mc.brand_name, um.custom_medicine_name) AS medicine_name,
            responder.full_name AS checking_name, dl.event_id IS NOT NULL AS resolved
        """ + ELIGIBLE_MEMBERS + """
        JOIN medicine_circle_permissions p ON p.membership_id = m.id
        JOIN medicine_circle_alerts a ON a.user_id = m.care_recipient_id
            AND a.scheduled_at >= GREATEST(p.share_enabled_at, p.alerts_enabled_at)
        JOIN user_medicines um ON um.user_id = a.user_id AND um.id = a.user_medicine_id
        LEFT JOIN medicine_catalog mc ON mc.id = um.medicine_id
        LEFT JOIN users responder ON responder.id = a.checking_by
        LEFT JOIN medicine_dose_logs dl ON dl.user_id = a.user_id
            AND dl.user_medicine_id = a.user_medicine_id AND dl.log_date = a.schedule_date AND dl.slot = a.slot
        WHERE m.invitee_id = ? AND m.status = 'ACTIVE' AND m.relationship_type = 'GUARDIAN'
            AND p.share_enabled_at IS NOT NULL AND p.alerts_enabled_at IS NOT NULL
        """;

    private final JdbcTemplate db;

    MedicineCircleRepository(JdbcTemplate db) {
        this.db = db;
    }

    List<Permission> permissions(UUID actor) {
        return db.query("""
            SELECT m.id, m.care_recipient_id, patient.full_name AS patient_name, guardian.full_name AS guardian_name,
                p.share_enabled_at IS NOT NULL AS shared, p.alerts_enabled_at IS NOT NULL AS subscribed
            """ + ELIGIBLE_MEMBERS + """
            LEFT JOIN medicine_circle_permissions p ON p.membership_id = m.id
            WHERE (m.care_recipient_id = ? OR m.invitee_id = ?) AND m.status = 'ACTIVE'
              AND m.relationship_type = 'GUARDIAN'
            ORDER BY m.created_at, m.id
            """, (rs, row) -> {
                boolean owner = actor.equals(rs.getObject("care_recipient_id", UUID.class));
                return new Permission(rs.getObject("id", UUID.class), owner,
                    rs.getString(owner ? "guardian_name" : "patient_name"), rs.getBoolean("shared"),
                    rs.getBoolean("subscribed"));
            }, actor, actor);
    }

    void changePermission(UUID membershipId, boolean owner, boolean enabled, Instant now) {
        String column = owner ? "share_enabled_at" : "alerts_enabled_at";
        db.update("""
            INSERT INTO medicine_circle_permissions (membership_id, %1$s) VALUES (?, ?)
            ON CONFLICT (membership_id) DO UPDATE SET %1$s = CASE
                WHEN EXCLUDED.%1$s IS NULL THEN NULL
                ELSE COALESCE(medicine_circle_permissions.%1$s, EXCLUDED.%1$s) END
            """.formatted(column), membershipId, enabled ? utc(now) : null);
    }

    List<UUID> monitoredUsers() {
        return db.query("""
            SELECT DISTINCT m.care_recipient_id
            """ + ELIGIBLE_MEMBERS + """
            JOIN medicine_circle_permissions p ON p.membership_id = m.id
            WHERE m.status = 'ACTIVE' AND m.relationship_type = 'GUARDIAN'
                AND p.share_enabled_at IS NOT NULL AND p.alerts_enabled_at IS NOT NULL
                AND EXISTS (SELECT 1 FROM user_medicines um
                    WHERE um.user_id = m.care_recipient_id AND um.critical AND NOT um.as_needed
                    AND (um.schedule_end_date IS NULL OR um.schedule_end_date >= CURRENT_DATE - 2)
                    AND (um.duration_days IS NULL OR um.start_date + um.duration_days >= CURRENT_DATE - 2))
            """, (rs, row) -> rs.getObject(1, UUID.class));
    }

    boolean sharedBefore(UUID owner, OffsetDateTime scheduledAt) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS (SELECT 1
            """ + ELIGIBLE_MEMBERS + """
            JOIN medicine_circle_permissions p ON p.membership_id = m.id
            WHERE m.care_recipient_id = ? AND m.status = 'ACTIVE' AND m.relationship_type = 'GUARDIAN'
                AND p.share_enabled_at <= ? AND p.alerts_enabled_at <= ?)
            """, Boolean.class, owner, scheduledAt, scheduledAt));
    }

    void confirmSync(UUID userId, Instant now) {
        db.update("""
            INSERT INTO medicine_sync_presence (user_id, confirmed_at) VALUES (?, ?)
            ON CONFLICT (user_id) DO UPDATE
                SET confirmed_at = GREATEST(medicine_sync_presence.confirmed_at, EXCLUDED.confirmed_at)
            """, userId, utc(now));
    }

    Optional<OffsetDateTime> lastConfirmedSync(UUID userId) {
        return db.query("SELECT confirmed_at FROM medicine_sync_presence WHERE user_id = ?",
            (rs, row) -> rs.getObject(1, OffsetDateTime.class), userId).stream().findFirst();
    }

    void insertAlert(UUID userId, UUID medicineId, LocalDate date, String slot, OffsetDateTime scheduledAt,
                     Instant now, Detection detection) {
        db.update("""
            INSERT INTO medicine_circle_alerts (id, user_id, user_medicine_id, schedule_date, slot,
                scheduled_at, detected_at, detection) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (user_id, user_medicine_id, schedule_date, slot) DO NOTHING
            """, UUID.randomUUID(), userId, medicineId, date, slot, scheduledAt, utc(now), detection.name());
    }

    List<Alert> inbox(UUID guardian) {
        return readAlerts(INBOX + " ORDER BY a.scheduled_at DESC LIMIT 50", guardian);
    }

    Optional<Alert> find(UUID guardian, UUID id) {
        return readAlerts(INBOX + " AND a.id = ?", guardian, id).stream().findFirst();
    }

    void assign(UUID alertId, UUID guardian) {
        db.update("UPDATE medicine_circle_alerts SET checking_by = ? WHERE id = ? AND checking_by IS NULL",
            guardian, alertId);
    }

    private List<Alert> readAlerts(String sql, Object... args) {
        return db.query(sql, (rs, row) -> new Alert(rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class), rs.getString("owner_name"),
            rs.getObject("user_medicine_id", UUID.class), rs.getString("medicine_name"),
            rs.getObject("schedule_date", LocalDate.class), Slot.valueOf(rs.getString("slot")),
            rs.getObject("scheduled_at", OffsetDateTime.class), Detection.valueOf(rs.getString("detection")),
            rs.getObject("checking_by", UUID.class), rs.getString("checking_name"), rs.getBoolean("resolved")), args);
    }

    private OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
