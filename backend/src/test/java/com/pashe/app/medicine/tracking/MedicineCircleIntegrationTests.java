
package com.pashe.app.medicine.tracking;

import com.pashe.app.identity.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "pashe.medicine.circle-alerts-enabled=false")
@AutoConfigureMockMvc
@Transactional
class MedicineCircleIntegrationTests {
    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private static final AtomicInteger TEST_IP = new AtomicInteger();
    private static final String TRACKING = "/api/v1/medicine/tracking";
    private static final String CIRCLE = TRACKING + "/circle";
    private static final String PASSWORD = "Synthetic-circle-test-2026!";

    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private PasswordEncoder passwords;
    @Autowired private JdbcTemplate db;
    @Autowired private MedicineCircleService circle;
    @Autowired private Clock clock;

    @Test
    void alertsRequireTwoOptInsAndPermitOnlyTheAuthorizedGuardianToRecordGiven() throws Exception {
        var patient = account();
        var guardian = account();
        var stranger = account();
        var membership = membership(patient.id(), guardian.id());
        var medicine = courseDueTwoHoursAgo(patient.id(), "Critical synthetic test");

        circle.scan(patient.id());
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies())).andExpect(jsonPath("$").isEmpty());
        permission(patient, membership, true);
        circle.scan(patient.id());
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies())).andExpect(jsonPath("$").isEmpty());
        permission(guardian, membership, true);
        db.update("""
            UPDATE medicine_circle_permissions SET share_enabled_at = clock_timestamp() - interval '1 day',
                alerts_enabled_at = clock_timestamp() - interval '1 day' WHERE membership_id = ?
            """, membership);

        circle.scan(patient.id());
        circle.scan(patient.id());
        UUID alert = db.queryForObject("SELECT id FROM medicine_circle_alerts WHERE user_medicine_id = ?",
            UUID.class, medicine);
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies()))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].detection").value("UNKNOWN"));
        mvc.perform(get(CIRCLE + "/alerts").cookie(stranger.cookies())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(post(CIRCLE + "/alerts/" + alert + "/given").cookie(stranger.cookies()).with(csrf()))
            .andExpect(status().isNotFound());
        mvc.perform(post(CIRCLE + "/alerts/" + alert + "/checking").cookie(guardian.cookies()).with(csrf()))
            .andExpect(status().isNoContent());
        mvc.perform(post(CIRCLE + "/alerts/" + alert + "/given").cookie(guardian.cookies()).with(csrf()))
            .andExpect(status().isNoContent());
        mvc.perform(post(CIRCLE + "/alerts/" + alert + "/given").cookie(guardian.cookies()).with(csrf()))
            .andExpect(status().isNoContent());
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies()))
            .andExpect(jsonPath("$[0].resolved").value(true))
            .andExpect(jsonPath("$[0].checkingBy").value(guardian.id().toString()));
        assertEquals(guardian.id(), db.queryForObject("""
            SELECT logged_by FROM medicine_dose_logs WHERE user_medicine_id = ?
            """, UUID.class, medicine));
        assertEquals(0, db.queryForObject("""
            SELECT remaining_quantity FROM user_medicines WHERE id = ?
            """, java.math.BigDecimal.class, medicine).compareTo(java.math.BigDecimal.ONE));

        permission(patient, membership, false);
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(post(CIRCLE + "/alerts/" + alert + "/given").cookie(guardian.cookies()).with(csrf()))
            .andExpect(status().isNotFound());
    }

    @Test
    void treatsConfirmedSyncAfterTheDueTimeAsUnrecordedAndHonorsConfiguredGrace() throws Exception {
        var patient = account();
        var guardian = account();
        UUID membership = membership(patient.id(), guardian.id());
        UUID medicine = courseDueTwoHoursAgo(patient.id(), "Synthetic reminder");
        permission(patient, membership, true);
        permission(guardian, membership, true);
        db.update("""
            UPDATE medicine_circle_permissions SET share_enabled_at = clock_timestamp() - interval '1 day',
                alerts_enabled_at = clock_timestamp() - interval '1 day' WHERE membership_id = ?
            """, membership);

        mvc.perform(put(TRACKING + "/stock/" + medicine + "/grace")
                .cookie(patient.cookies()).with(csrf()).contentType("application/json").content("{\"minutes\":180}"))
            .andExpect(status().isNoContent());
        circle.scan(patient.id());
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies())).andExpect(jsonPath("$").isEmpty());

        mvc.perform(post(TRACKING + "/sync-presence").cookie(patient.cookies()).with(csrf())
                .contentType("application/json").content("{\"account\":\"" + patient.id() + "\"}"))
            .andExpect(status().isNoContent());
        mvc.perform(put(TRACKING + "/stock/" + medicine + "/grace")
                .cookie(patient.cookies()).with(csrf()).contentType("application/json").content("{\"minutes\":60}"))
            .andExpect(status().isNoContent());
        circle.scan(patient.id());
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies()))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].detection").value("MISSED"));

        db.update("UPDATE care_circle_memberships SET status = 'REVOKED' WHERE id = ?", membership);
        mvc.perform(get(CIRCLE + "/alerts").cookie(guardian.cookies())).andExpect(jsonPath("$").isEmpty());
    }

    private void permission(Account account, UUID membership, boolean enabled) throws Exception {
        mvc.perform(put(CIRCLE + "/permissions/" + membership).cookie(account.cookies()).with(csrf())
                .contentType("application/json").content("{\"enabled\":" + enabled + "}"))
            .andExpect(status().isNoContent());
    }

    private UUID membership(UUID patient, UUID guardian) {
        UUID membership = UUID.randomUUID();
        db.update("""
            INSERT INTO care_circle_memberships
                (id, care_recipient_id, invitee_id, inviter_id, relationship_type, status,
                    recipient_consented_at, invitee_consented_at, created_at, updated_at)
            VALUES (?, ?, ?, ?, 'GUARDIAN', 'ACTIVE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, membership, patient, guardian, patient);
        return membership;
    }

    private UUID courseDueTwoHoursAgo(UUID user, String name) {
        var due = clock.instant().atZone(DHAKA).minusHours(2).withSecond(0).withNano(0);
        db.update("INSERT INTO medicine_preferences (user_id, breakfast_time) VALUES (?, ?)", user, due.toLocalTime());
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO user_medicines (id, user_id, custom_medicine_name, dose_quantity,
                dose_unit, dose_pattern, start_date, duration_days, critical, remaining_quantity, created_by)
            VALUES (?, ?, ?, 1, 'tablet', '1+0+0', ?, 1, TRUE, 2, ?)
            """, id, user, name, due.toLocalDate(), user);
        return id;
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var user = users.create("Synthetic Circle Account", email, "01712345678", passwords.encode(PASSWORD), true);
        var cookies = mvc.perform(post("/api/v1/auth/login").with(csrf()).with(request -> {
                request.setRemoteAddr("198.51.100." + TEST_IP.incrementAndGet());
                return request;
            }).contentType("application/json")
            .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getCookies();
        return new Account(user, cookies);
    }

    private record Account(UUID id, Cookie[] cookies) {}
}
