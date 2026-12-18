package com.pashe.app.blood.donation;

import com.pashe.app.blood.donor.DonorProfileRepository;
import com.pashe.app.blood.donor.DonorProfileRequest;
import com.pashe.app.blood.matching.DonorAlertRepository;
import com.pashe.app.blood.matching.DonorMatchingService;
import com.pashe.app.blood.request.BloodRequestRepository;
import java.time.LocalDate;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in real PostgreSQL test. Uses a temporary, isolated schema on a local test database. */
@EnabledIfEnvironmentVariable(named = "PASHE_F4_TEST_JDBC_URL", matches = ".+")
class DonationConfirmationPostgresTest {
    @Test void concurrentConfirmationCountsOnceAndProtectsConfirmedDate() throws Exception {
        String schema = "f4_test_" + UUID.randomUUID().toString().replace("-", "");
        var ds = new DriverManagerDataSource(System.getenv("PASHE_F4_TEST_JDBC_URL"),
                System.getenv("PASHE_F4_TEST_DB_USER"), System.getenv("PASHE_F4_TEST_DB_PASSWORD"));
        Properties props = new Properties(); props.setProperty("currentSchema", schema);
        ds.setConnectionProperties(props);
        JdbcTemplate db = new JdbcTemplate(ds);
        try {
            Flyway.configure().dataSource(ds).schemas(schema).defaultSchema(schema).load().migrate();
            UUID requester = UUID.randomUUID(), donor = UUID.randomUUID(), request = UUID.randomUUID();
            for (UUID user : new UUID[]{requester, donor}) {
                db.update("INSERT INTO users(id, full_name, email, password_hash) VALUES (?, ?, ?, ?)", user, "Test User", user + "@example.invalid", "test-only");
            }
            db.update("INSERT INTO blood_donor_profiles(user_id, blood_group, area, available) VALUES (?, 'O+', 'Dhaka', TRUE)", donor);
            db.update("""
                INSERT INTO blood_requests(id, requester_user_id, blood_group, required_units, hospital_name, urgency, expires_at, accepted_donors_count)
                VALUES (?, ?, 'O+', 1, 'Test Hospital', 'URGENT', clock_timestamp() + interval '1 hour', 1)
                """, request, requester);
            db.update("""
                INSERT INTO blood_donor_alerts(request_id, donor_user_id, distance_km, response_status, responded_at)
                VALUES (?, ?, 1, 'ACCEPTED', clock_timestamp())
                """, request, donor);
            var donors = new DonorProfileRepository(db);
            var requests = new BloodRequestRepository(db);
            var records = new DonationRecordRepository(db);
            var matching = new DonorMatchingService(donors, 120, true, "5,10", "Asia/Dhaka");
            var service = new DonationConfirmationService(records, new DonorAlertRepository(db), requests, donors, matching);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
            UUID code = tx.execute(status -> service.issueCode(donor, request).code());
            assertEquals(code, tx.execute(status -> service.issueCode(donor, request).code()));
            CountDownLatch start = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var a = pool.submit(() -> { start.await(); return tx.execute(status -> service.confirm(requester, request, code)); });
                var b = pool.submit(() -> { start.await(); return tx.execute(status -> service.confirm(requester, request, code)); });
                start.countDown();
                assertEquals(1, a.get(15, TimeUnit.SECONDS).confirmedUnits());
                assertEquals(1, b.get(15, TimeUnit.SECONDS).confirmedUnits());
            }
            var saved = requests.findByIdForRequester(request, requester).orElseThrow();
            assertEquals(1, saved.confirmedUnits());
            assertEquals("FULFILLED", saved.status());
            assertEquals(1, records.history(donor).size());
            LocalDate date = donors.findByUserId(donor).orElseThrow().lastDonationDate();
            assertNotNull(date);
            donors.save(donor, new DonorProfileRequest("O+", "Dhaka", null, true));
            assertEquals(date, donors.findByUserId(donor).orElseThrow().lastDonationDate());
            assertEquals(date.plusDays(120), service.history(donor).nextEligibleDate());
        } finally {
            db.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }
}
