package com.pashe.app.healthpassport;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class HealthPassportRepository {
    private final JdbcTemplate db;

    public HealthPassportRepository(JdbcTemplate db) { this.db = db; }

    private HealthPassport mapRow(ResultSet rs) throws SQLException {
        return new HealthPassport(rs.getString("blood_group"), rs.getString("allergies"),
                rs.getString("medical_conditions"), rs.getString("current_medicines"),
                rs.getString("emergency_contacts"), rs.getObject("updated_at", OffsetDateTime.class));
    }

    public record StoredOwner(HealthPassport passport, String tokenHash, String encryptedToken) {}

    public Optional<StoredOwner> findOwner(UUID userId) {
        return db.query("""
                SELECT p.*, t.token_hash, t.encrypted_token
                FROM health_passports p LEFT JOIN health_passport_tokens t ON t.user_id = p.user_id
                WHERE p.user_id = ?
                """, (rs, n) -> new StoredOwner(mapRow(rs), rs.getString("token_hash"), rs.getString("encrypted_token")),
                userId).stream().findFirst();
    }

    /** Both medical and donor writes acquire this same owner lock first. */
    public void lockUser(UUID userId) {
        db.queryForObject("SELECT id FROM users WHERE id = ? FOR NO KEY UPDATE", UUID.class, userId);
    }

    public Optional<String> findBloodGroup(UUID userId) {
        return db.query("SELECT blood_group FROM health_passports WHERE user_id = ?",
                (rs, n) -> rs.getString("blood_group"), userId).stream().findFirst();
    }

    /** Legacy donor PUT must preserve all other medical fields. */
    public void saveBloodGroup(UUID userId, String bloodGroup) {
        db.update("""
                INSERT INTO health_passports (user_id, blood_group) VALUES (?, ?)
                ON CONFLICT (user_id) DO UPDATE SET blood_group = EXCLUDED.blood_group,
                    updated_at = clock_timestamp()
                WHERE health_passports.blood_group <> EXCLUDED.blood_group
                """, userId, bloodGroup);
    }

    public void save(UUID userId, HealthPassportRequest r) {
        db.update("""
                INSERT INTO health_passports (user_id, blood_group, allergies, medical_conditions,
                    current_medicines, emergency_contacts)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET blood_group = EXCLUDED.blood_group,
                    allergies = EXCLUDED.allergies, medical_conditions = EXCLUDED.medical_conditions,
                    current_medicines = EXCLUDED.current_medicines,
                    emergency_contacts = EXCLUDED.emergency_contacts, updated_at = clock_timestamp()
                """, userId, r.bloodGroup(), r.allergies().strip(), r.medicalConditions().strip(),
                r.currentMedicines().strip(), r.emergencyContacts().strip());
    }

    /** Serialize token issuance and revocation for a given passport. */
    public boolean lockPassport(UUID userId) {
        return !db.query("SELECT user_id FROM health_passports WHERE user_id = ? FOR UPDATE",
                (rs, n) -> rs.getObject("user_id", UUID.class), userId).isEmpty();
    }

    public void replaceToken(UUID userId, String tokenHash, String encryptedToken) {
        db.update("""
                INSERT INTO health_passport_tokens (user_id, token_hash, encrypted_token) VALUES (?, ?, ?)
                ON CONFLICT (user_id) DO UPDATE SET token_hash = EXCLUDED.token_hash,
                    encrypted_token = EXCLUDED.encrypted_token, created_at = clock_timestamp()
                """, userId, tokenHash, encryptedToken);
    }

    public void revokeToken(UUID userId) {
        db.update("DELETE FROM health_passport_tokens WHERE user_id = ?", userId);
    }

    public Optional<HealthPassport> findEmergency(String tokenHash) {
        return db.query("""
                SELECT p.* FROM health_passports p
                JOIN health_passport_tokens t ON t.user_id = p.user_id
                JOIN users u ON u.id = p.user_id
                WHERE t.token_hash = ? AND u.enabled = TRUE AND u.email_verified = TRUE
                """, (rs, n) -> mapRow(rs), tokenHash).stream().findFirst();
    }
}
