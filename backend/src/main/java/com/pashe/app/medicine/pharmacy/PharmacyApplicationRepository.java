
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.medicine.shared.MedicineImageUpload.Image;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.PharmacyApplicationDtos.*;

@Repository
class PharmacyApplicationRepository {
    private static final String PROFILE = """
        SELECT id, shop_name, owner_name, phone, address, latitude, longitude, licence_number,
            discount_percent, status, review_reason, phone_verified_at, phone_verification_mode, updated_at
        FROM medicine_pharmacies
        """;
    private final JdbcTemplate db;

    PharmacyApplicationRepository(JdbcTemplate db) {
        this.db = db;
    }

    Optional<View> findMine(UUID actor) {
        return db.query(PROFILE + " WHERE owner_id = ?", this::view, actor).stream().findFirst();
    }

    List<View> reviewQueue(Status status) {
        return db.query(PROFILE + " WHERE status = ? ORDER BY updated_at DESC, id LIMIT 100", this::view, status.name());
    }

    void lockOwner(UUID owner) {
        db.query("SELECT id FROM users WHERE id = ? FOR UPDATE", rs -> {}, owner);
    }

    Optional<View> findLocked(UUID id) {
        return db.query(PROFILE + " WHERE id = ? FOR UPDATE", this::view, id).stream().findFirst();
    }

    void insert(UUID owner, Application profile, Image licence) {
        db.update("""
            INSERT INTO medicine_pharmacies (id, owner_id, shop_name, owner_name, phone, address, latitude,
                longitude, licence_number, discount_percent, licence_image, licence_content_type)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, UUID.randomUUID(), owner, profile.shopName().strip(), profile.ownerName().strip(), phone(profile.phone()),
            profile.address().strip(), profile.latitude(), profile.longitude(), profile.licenceNumber().strip(),
            profile.discountPercent(), licence.bytes(), licence.contentType());
    }

    void update(UUID id, Application profile, Image licence, boolean reviewAgain, boolean clearPhoneVerification) {
        db.update("""
            UPDATE medicine_pharmacies SET shop_name = ?, owner_name = ?, phone = ?, address = ?, latitude = ?,
                longitude = ?, licence_number = ?, discount_percent = ?,
                licence_image = COALESCE(?, licence_image), licence_content_type = COALESCE(?, licence_content_type),
                phone_verified_at = CASE WHEN ? THEN NULL ELSE phone_verified_at END,
                phone_verification_mode = CASE WHEN ? THEN NULL ELSE phone_verification_mode END,
                status = CASE WHEN ? THEN 'PENDING' ELSE status END,
                review_reason = CASE WHEN ? THEN NULL ELSE review_reason END,
                reviewed_by = CASE WHEN ? THEN NULL ELSE reviewed_by END, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """, profile.shopName().strip(), profile.ownerName().strip(), phone(profile.phone()), profile.address().strip(),
            profile.latitude(), profile.longitude(), profile.licenceNumber().strip(), profile.discountPercent(),
            licence == null ? null : licence.bytes(), licence == null ? null : licence.contentType(),
            clearPhoneVerification, clearPhoneVerification, reviewAgain, reviewAgain, reviewAgain, id);
    }

    void review(UUID id, Status status, UUID reviewer, String reason) {
        db.update("""
            UPDATE medicine_pharmacies SET status = ?, review_reason = ?, reviewed_by = ?,
                updated_at = CURRENT_TIMESTAMP WHERE id = ?
            """, status.name(), reason, reviewer, id);
    }

    Optional<Image> licence(UUID id) {
        return db.query("SELECT licence_image, licence_content_type FROM medicine_pharmacies WHERE id = ?",
            (rs, row) -> new Image(rs.getBytes(1), rs.getString(2)), id).stream().findFirst();
    }

    static String phone(String value) {
        return value.startsWith("+") ? value : "+88" + value;
    }

    private View view(ResultSet rs, int row) throws SQLException {
        return new View(rs.getObject("id", UUID.class), rs.getString("shop_name"), rs.getString("owner_name"),
            rs.getString("phone"), rs.getString("address"), rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
            rs.getString("licence_number"), rs.getBigDecimal("discount_percent"), Status.valueOf(rs.getString("status")),
            rs.getString("review_reason"), rs.getObject("phone_verified_at") != null,
            rs.getString("phone_verification_mode"), rs.getObject("updated_at", OffsetDateTime.class));
    }
}
