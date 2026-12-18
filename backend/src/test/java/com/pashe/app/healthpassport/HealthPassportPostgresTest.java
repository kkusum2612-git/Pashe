package com.pashe.app.healthpassport;

import com.pashe.app.blood.donor.DonorProfileRepository;
import com.pashe.app.blood.donor.DonorProfileRequest;
import com.pashe.app.blood.donor.DonorProfileService;
import java.util.Base64;
import java.util.Properties;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in migration and persistence test against an isolated PostgreSQL schema. */
@EnabledIfEnvironmentVariable(named = "PASHE_F5_TEST_JDBC_URL", matches = ".+")
class HealthPassportPostgresTest {
    @Test void migratesExistingProfilesAndRecoversQrWithoutChangingPublicToken() {
        String schema = "f5_test_" + UUID.randomUUID().toString().replace("-", "");
        var ds = new DriverManagerDataSource(System.getenv("PASHE_F5_TEST_JDBC_URL"),
                System.getenv("PASHE_F5_TEST_DB_USER"), System.getenv("PASHE_F5_TEST_DB_PASSWORD"));
        Properties props = new Properties(); props.setProperty("currentSchema", schema);
        ds.setConnectionProperties(props);
        JdbcTemplate db = new JdbcTemplate(ds);
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        var tokens = new HealthPassportTokenService(key);
        try {
            Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema)
                    .target("20261218115000").load().migrate();
            UUID owner = UUID.randomUUID(), donorOnly = UUID.randomUUID(), medicalOnly = UUID.randomUUID();
            for (UUID user : new UUID[]{owner, donorOnly, medicalOnly}) {
                db.update("INSERT INTO users(id, full_name, email, password_hash, email_verified) VALUES (?, ?, ?, ?, TRUE)",
                        user, "Synthetic User", user + "@example.invalid", "test-only");
            }
            db.update("INSERT INTO blood_donor_profiles(user_id, blood_group, area, available) VALUES (?, 'O+', 'Dhaka', TRUE), (?, 'B+', 'Dhaka', FALSE)", owner, donorOnly);
            db.update("INSERT INTO health_passports(user_id, blood_group, allergies) VALUES (?, 'A+', 'Synthetic allergy')", owner);
            String legacy = tokens.generate();
            db.update("INSERT INTO health_passport_tokens(user_id, token_hash) VALUES (?, ?)", owner, tokens.hash(legacy));
            Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema).load().migrate();
            var medical = new HealthPassportRepository(db);
            var donors = new DonorProfileRepository(db);
            var service = new HealthPassportService(medical, tokens, donors);
            var donorService = new DonorProfileService(donors, medical);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));

            assertEquals("UNKNOWN", service.get(owner).passport().bloodGroup());
            assertEquals("Synthetic allergy", service.get(owner).passport().allergies());
            assertTrue(service.get(owner).tokenActive());
            assertNull(service.get(owner).token());
            assertEquals("UNKNOWN", service.emergency(legacy).bloodGroup());
            assertFalse(donors.findByUserId(owner).orElseThrow().available());
            assertEquals("B+", service.get(donorOnly).passport().bloodGroup());

            var input = new HealthPassportRequest("O-", "Synthetic allergy", "", "", "");
            tx.execute(status -> service.save(owner, input));
            assertEquals("O-", donors.findByUserId(owner).orElseThrow().bloodGroup());
            assertFalse(donors.findByUserId(owner).orElseThrow().available());
            tx.execute(status -> service.save(medicalOnly, input));
            assertTrue(donors.findByUserId(medicalOnly).isEmpty());

            String token = tx.execute(status -> service.issue(owner).token());
            var reopened = new HealthPassportService(medical, new HealthPassportTokenService(key), donors);
            assertEquals(token, reopened.get(owner).token());
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.emergency(legacy));
            assertEquals("O-", service.emergency(token).bloodGroup());
            tx.execute(status -> donorService.saveProfile(owner, new DonorProfileRequest("B-", "Dhaka", null, false)));
            assertEquals("B-", service.emergency(token).bloodGroup());
            assertEquals("Synthetic allergy", service.emergency(token).allergies());
            tx.executeWithoutResult(status -> service.revoke(owner));
            assertFalse(reopened.get(owner).tokenActive());
            assertNull(reopened.get(owner).token());
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> reopened.emergency(token));
        } finally {
            db.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
