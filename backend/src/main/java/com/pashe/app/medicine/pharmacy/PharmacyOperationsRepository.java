
package com.pashe.app.medicine.pharmacy;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.pashe.app.medicine.pharmacy.PharmacyOperationsDtos.*;

@Repository
class PharmacyOperationsRepository {
    private static final String SELECT_SHOP = """
        SELECT p.id, p.shop_name, p.address, p.phone, p.latitude, p.longitude, p.discount_percent,
            p.hours_override, p.override_until, p.phone_verification_mode FROM medicine_pharmacies p
        """;
    private static final String PUBLIC_SHOP = """
        JOIN users u ON u.id = p.owner_id AND u.enabled AND u.email_verified
        WHERE p.status = 'APPROVED' AND p.phone_verified_at IS NOT NULL
          AND (p.phone_verification_mode = 'SMS' OR (? AND p.phone_verification_mode = 'DEMO'))
        """;
    private final JdbcTemplate db;

    PharmacyOperationsRepository(JdbcTemplate db) {
        this.db = db;
    }

    record ShopRow(UUID id, String name, String address, String phone, BigDecimal latitude, BigDecimal longitude,
                   BigDecimal discountPercent, OverrideMode mode, OffsetDateTime until, boolean demo) {}

    Optional<ShopRow> own(UUID owner, boolean lock) {
        return db.query(SELECT_SHOP + " WHERE p.owner_id = ? AND p.status = 'APPROVED'"
            + (lock ? " FOR UPDATE OF p" : ""), this::mapShop, owner).stream().findFirst();
    }

    Optional<ShopRow> published(UUID shop, boolean demo) {
        return db.query(SELECT_SHOP + PUBLIC_SHOP + " AND p.id = ?", this::mapShop, demo, shop).stream().findFirst();
    }

    Optional<ShopRow> previousReservationShop(UUID shop) {
        return db.query(SELECT_SHOP + " WHERE p.id = ?", this::mapShop, shop).stream().findFirst();
    }

    List<ShopRow> nearLatitude(BigDecimal latitude, BigDecimal latitudeDelta, boolean demo) {
        return db.query(SELECT_SHOP + PUBLIC_SHOP + " AND p.latitude BETWEEN ? AND ?",
            this::mapShop, demo, latitude.subtract(latitudeDelta), latitude.add(latitudeDelta));
    }

    Optional<ShopRow> lockPublished(UUID shop, boolean demo) {
        return db.query(SELECT_SHOP + PUBLIC_SHOP + " AND p.id = ? FOR UPDATE OF p",
            this::mapShop, demo, shop).stream().findFirst();
    }

    List<ShopRow> directory(String search, boolean demo) {
        return db.query(SELECT_SHOP + PUBLIC_SHOP + """
            AND (p.shop_name ILIKE '%' || ? || '%' OR p.address ILIKE '%' || ? || '%')
            ORDER BY p.shop_name, p.id LIMIT 100
            """, this::mapShop, demo, search, search);
    }

    List<WeeklyHour> hours(UUID shop) {
        return db.query("""
            SELECT weekday, opens_at, closes_at FROM medicine_pharmacy_hours
            WHERE pharmacy_id = ? ORDER BY weekday
            """, (rs, row) -> new WeeklyHour(rs.getInt(1), rs.getObject(2, LocalTime.class),
            rs.getObject(3, LocalTime.class)), shop);
    }

    void replaceHours(UUID shop, List<WeeklyHour> hours) {
        db.update("DELETE FROM medicine_pharmacy_hours WHERE pharmacy_id = ?", shop);
        if (!hours.isEmpty()) {
            db.batchUpdate("""
                INSERT INTO medicine_pharmacy_hours (pharmacy_id, weekday, opens_at, closes_at) VALUES (?, ?, ?, ?)
                """, hours.stream().map(day -> new Object[] { shop, day.weekday(), day.opensAt(), day.closesAt() }).toList());
        }
    }

    void override(UUID shop, OverrideMode mode, OffsetDateTime until) {
        db.update("UPDATE medicine_pharmacies SET hours_override = ?, override_until = ? WHERE id = ?",
            mode.name(), until, shop);
    }

    void stock(UUID shop, UUID medicineId, StockInput stock) {
        db.update("""
            INSERT INTO medicine_pharmacy_stock (pharmacy_id, medicine_id, status, price_override) VALUES (?, ?, ?, ?)
            ON CONFLICT (pharmacy_id, medicine_id) DO UPDATE SET status = EXCLUDED.status,
                price_override = EXCLUDED.price_override, updated_at = clock_timestamp()
            """, shop, medicineId, stock.status().name(), stock.priceOverride());
    }

    List<Stock> stock(UUID shop, String query) {
        return db.query("""
            SELECT s.medicine_id, m.brand_name, s.status, s.price_override, m.mrp, s.updated_at
            FROM medicine_pharmacy_stock s JOIN medicine_catalog m ON m.id = s.medicine_id
            WHERE s.pharmacy_id = ? AND m.active AND m.brand_name ILIKE '%' || ? || '%'
            ORDER BY m.brand_name, m.id LIMIT 100
            """, (rs, row) -> new Stock(rs.getObject(1, UUID.class), rs.getString(2), StockState.valueOf(rs.getString(3)),
            rs.getBigDecimal(4), rs.getBigDecimal(5), rs.getObject(6, OffsetDateTime.class)), shop, query);
    }

    private ShopRow mapShop(ResultSet rs, int row) throws SQLException {
        return new ShopRow(rs.getObject("id", UUID.class), rs.getString("shop_name"), rs.getString("address"),
            rs.getString("phone"), rs.getBigDecimal("latitude"), rs.getBigDecimal("longitude"),
            rs.getBigDecimal("discount_percent"), OverrideMode.valueOf(rs.getString("hours_override")),
            rs.getObject("override_until", OffsetDateTime.class), "DEMO".equals(rs.getString("phone_verification_mode")));
    }
}
