package com.pashe.app.blood.contact;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BloodContactRepository {
    private final JdbcTemplate db;

    public BloodContactRepository(JdbcTemplate db) { this.db = db; }

    // Recheck the database deadline, status and individual confirmation on every read.
    // Keep the accepted-donor list even when contact fields must be redacted.
    private static final String ACTIVE = """
        r.status = 'ACTIVE' AND r.expires_at > statement_timestamp()
        AND r.confirmed_units < r.required_units
        """;

    public Optional<BloodContactView> forRequester(UUID requesterId, UUID requestId) {
        return read("""
            SELECT r.contact_sharing_enabled AS sharing_enabled, (%s) AS can_share,
                   a.donor_user_id IS NOT NULL AS has_peer,
                   d.confirmed_at IS NOT NULL AS confirmed,
                   CASE WHEN (%s) AND d.confirmed_at IS NULL
                        AND a.contact_sharing_enabled AND u.enabled AND u.email_verified
                        THEN u.full_name END AS name,
                   CASE WHEN (%s) AND d.confirmed_at IS NULL
                        AND a.contact_sharing_enabled AND u.enabled AND u.email_verified
                        THEN NULLIF(btrim(u.phone_number), '') END AS phone
            FROM blood_requests r
            LEFT JOIN blood_donor_alerts a ON a.request_id = r.id AND a.response_status = 'ACCEPTED'
            LEFT JOIN users u ON u.id = a.donor_user_id
            LEFT JOIN blood_donation_records d ON d.request_id = r.id AND d.donor_user_id = a.donor_user_id
            WHERE r.id = ? AND r.requester_user_id = ?
            ORDER BY a.responded_at, a.donor_user_id
            """.formatted(ACTIVE, ACTIVE, ACTIVE), requestId, requesterId);
    }

    public Optional<BloodContactView> forDonor(UUID donorId, UUID requestId) {
        return read("""
            SELECT a.contact_sharing_enabled AS sharing_enabled,
                   ((%s) AND d.confirmed_at IS NULL) AS can_share,
                   TRUE AS has_peer, d.confirmed_at IS NOT NULL AS confirmed,
                   CASE WHEN (%s) AND d.confirmed_at IS NULL
                        AND r.contact_sharing_enabled AND u.enabled AND u.email_verified
                        THEN u.full_name END AS name,
                   CASE WHEN (%s) AND d.confirmed_at IS NULL
                        AND r.contact_sharing_enabled AND u.enabled AND u.email_verified
                        THEN NULLIF(btrim(u.phone_number), '') END AS phone
            FROM blood_donor_alerts a
            JOIN blood_requests r ON r.id = a.request_id
            JOIN users u ON u.id = r.requester_user_id
            LEFT JOIN blood_donation_records d ON d.request_id = r.id AND d.donor_user_id = a.donor_user_id
            WHERE r.id = ? AND a.donor_user_id = ? AND a.response_status = 'ACCEPTED'
            """.formatted(ACTIVE, ACTIVE, ACTIVE), requestId, donorId);
    }

    private Optional<BloodContactView> read(String sql, UUID requestId, UUID userId) {
        return db.query(sql, rs -> {
            if (!rs.next()) return Optional.empty();
            boolean canShare = rs.getBoolean("can_share");
            boolean sharingEnabled = canShare && rs.getBoolean("sharing_enabled");
            List<BloodContactView.Peer> contacts = new ArrayList<>();
            do {
                if (rs.getBoolean("has_peer")) {
                    contacts.add(new BloodContactView.Peer(rs.getString("name"),
                            rs.getString("phone"), rs.getBoolean("confirmed")));
                }
            } while (rs.next());
            return Optional.of(new BloodContactView(sharingEnabled, canShare, List.copyOf(contacts)));
        }, requestId, userId);
    }

    public boolean setRequesterConsent(UUID requesterId, UUID requestId, boolean enabled) {
        return db.update("""
            UPDATE blood_requests r SET contact_sharing_enabled = ?
            WHERE r.id = ? AND r.requester_user_id = ? AND (%s)
            """.formatted(ACTIVE), enabled, requestId, requesterId) == 1;
    }

    public boolean setDonorConsent(UUID donorId, UUID requestId, boolean enabled) {
        return db.update("""
            UPDATE blood_donor_alerts a SET contact_sharing_enabled = ?
            FROM blood_requests r
            WHERE r.id = a.request_id AND r.id = ? AND a.donor_user_id = ?
              AND a.response_status = 'ACCEPTED' AND (%s)
              AND NOT EXISTS (SELECT 1 FROM blood_donation_records d
                  WHERE d.request_id = r.id AND d.donor_user_id = a.donor_user_id
                  AND d.confirmed_at IS NOT NULL)
            """.formatted(ACTIVE), enabled, requestId, donorId) == 1;
    }
}
