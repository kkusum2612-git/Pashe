package com.pashe.app.blood.donation;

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
public class DonationRecordRepository {
    private final JdbcTemplate db;
    public DonationRecordRepository(JdbcTemplate db) { this.db = db; }

    private DonationRecord map(ResultSet rs, int row) throws SQLException {
        return new DonationRecord(rs.getObject("id", UUID.class), rs.getObject("request_id", UUID.class),
                rs.getObject("donor_user_id", UUID.class), rs.getObject("confirmation_code", UUID.class),
                rs.getObject("confirmed_at", OffsetDateTime.class), rs.getObject("donation_date", LocalDate.class),
                rs.getString("donor_name"), rs.getString("donor_blood_group"), rs.getString("hospital_name"));
    }

    public Optional<DonationRecord> findForAlert(UUID requestId, UUID donorId) {
        return db.query("SELECT * FROM blood_donation_records WHERE request_id = ? AND donor_user_id = ?",
                this::map, requestId, donorId).stream().findFirst();
    }

    public DonationRecord issue(UUID requestId, UUID donorId) {
        db.update("""
            INSERT INTO blood_donation_records(id, request_id, donor_user_id, confirmation_code)
            VALUES (?, ?, ?, ?) ON CONFLICT (request_id, donor_user_id) DO NOTHING
            """, UUID.randomUUID(), requestId, donorId, UUID.randomUUID());
        return findForAlert(requestId, donorId).orElseThrow();
    }

    public Optional<DonationRecord> findForCode(UUID requestId, UUID code) {
        return db.query("SELECT * FROM blood_donation_records WHERE request_id = ? AND confirmation_code = ?",
                this::map, requestId, code).stream().findFirst();
    }

    public boolean confirm(UUID id, UUID donorId, OffsetDateTime now, LocalDate date,
            String group, String hospital) {
        return db.update("""
            UPDATE blood_donation_records SET confirmed_at = ?, donation_date = ?,
                donor_name = (SELECT full_name FROM users WHERE id = ?),
                donor_blood_group = ?, hospital_name = ?
            WHERE id = ? AND donor_user_id = ? AND confirmed_at IS NULL
            """, now, date, donorId, group, hospital, id, donorId) == 1;
    }

    public Optional<LocalDate> latestConfirmedDate(UUID donorId) {
        return Optional.ofNullable(db.queryForObject("""
            SELECT MAX(donation_date) FROM blood_donation_records
            WHERE donor_user_id = ? AND confirmed_at IS NOT NULL
            """, LocalDate.class, donorId));
    }

    public List<DonationRecord> history(UUID donorId) {
        return db.query("""
            SELECT * FROM blood_donation_records WHERE donor_user_id = ? AND confirmed_at IS NOT NULL
            ORDER BY confirmed_at DESC, id
            """, this::map, donorId);
    }

    public Optional<DonationRecord> confirmedForDonor(UUID id, UUID donorId) {
        return db.query("""
            SELECT * FROM blood_donation_records WHERE id = ? AND donor_user_id = ? AND confirmed_at IS NOT NULL
            """, this::map, id, donorId).stream().findFirst();
    }
}
