
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.identity.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class UrgentMedicineFlowTests {
    private static final String URL = "/api/v1/medicine/urgent-requests";
    private static final String INBOX = URL + "/inbox";
    private static final AtomicInteger TEST_IP = new AtomicInteger();
    private static final String PATIENT_PHONE = "01812345678";

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate db;
    @Autowired private UserService users;
    @Autowired private PasswordEncoder passwords;
    @Autowired private UrgentMedicineService service;

    @Test
    void requestReplyReservationPickupAndRefillUsePrivateScopesAndIdempotentWrites() throws Exception {
        Account patient = account("Demo patient"), stranger = account("Other patient"), pharmacist = account("Nearby pharmacy");
        Account excluded = account("Closed pharmacy"), fartherPharmacist = account("Farther pharmacy");
        shop(pharmacist, "Demo Pharmacy", "90.405", true);
        shop(excluded, "Closed Pharmacy", "90.406", false);
        shop(fartherPharmacist, "Another Near Pharmacy", "90.408", true);
        UUID ingredient = ingredient("Urgent Demo Ingredient");
        UUID requested = catalog("Demo Prescription", ingredient, 5, true, false);
        UUID equivalent = catalog("Demo Equivalent", ingredient, 5, true, false);
        UUID wrongStrength = catalog("Demo Other Strength", ingredient, 10, true, false);
        UUID second = catalog("Demo Secondary", ingredient("Secondary Ingredient"), 2, false, false);
        UUID controlled = catalog("Demo Controlled", ingredient, 5, false, true);
        UUID refill = refill(patient, requested, 2);
        UUID rx = prescription(patient);
        UUID id = UUID.randomUUID();

        create(patient, id, null, lines(requested, second, refill)).andExpect(status().isBadRequest());
        create(patient, id, rx, single(controlled, 1)).andExpect(status().isBadRequest());
        create(patient, id, prescription(stranger), lines(requested, second, refill)).andExpect(status().isNotFound());
        create(patient, id, rx, lines(requested, second, refill))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.radiusKm").value(2))
            .andExpect(jsonPath("$.invitedCount").value(2));
        create(patient, id, rx, lines(requested, second, refill))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id.toString()));
        mvc.perform(get(URL + "/" + id).cookie(stranger.cookies())).andExpect(status().isNotFound());
        mvc.perform(get(INBOX).cookie(excluded.cookies())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(INBOX + "/" + id + "/prescription").cookie(excluded.cookies()))
            .andExpect(status().isNotFound());
        mvc.perform(get(INBOX).cookie(pharmacist.cookies()))
            .andExpect(jsonPath("$[0].patientName").isEmpty())
            .andExpect(jsonPath("$[0].patientPhone").isEmpty())
            .andExpect(jsonPath("$[0].latitude").doesNotExist())
            .andExpect(jsonPath("$[0].items[0].userMedicineId").isEmpty());
        mvc.perform(get(INBOX + "/" + id + "/prescription").cookie(pharmacist.cookies()))
            .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
            .andExpect(header().string("Cache-Control", "no-store, private"));

        mvc.perform(get(INBOX + "/" + id + "/alternatives/" + requested).cookie(pharmacist.cookies()))
            .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(equivalent.toString()));
        reply(pharmacist, id, offer(requested, wrongStrength, 2), offer(second, null, 0))
            .andExpect(status().isBadRequest());
        reply(pharmacist, id, offer(requested, equivalent, 2), offer(second, null, 0))
            .andExpect(status().isOk()).andExpect(jsonPath("$.reply.length()").value(2));
        mvc.perform(get(URL + "/" + id).cookie(patient.cookies())).andExpect(jsonPath("$.replies[0].shopName").value("Demo Pharmacy"))
            .andExpect(jsonPath("$.replies[0].allAvailable").value(false));
        UUID shop = db.queryForObject("SELECT id FROM medicine_pharmacies WHERE owner_id = ?", UUID.class, pharmacist.id());
        assertEquals("LOW", db.queryForObject("""
            SELECT status FROM medicine_pharmacy_stock WHERE pharmacy_id = ? AND medicine_id = ?
            """, String.class, shop, equivalent));
        postAs(patient, URL + "/" + id + "/reserve", "{\"pharmacyId\":\"" + shop + "\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESERVED"))
            .andExpect(jsonPath("$.holdUntil").isNotEmpty());
        postAs(patient, URL + "/" + id + "/reserve", "{\"pharmacyId\":\"" + shop + "\"}")
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESERVED"));
        mvc.perform(get(INBOX).cookie(fartherPharmacist.cookies())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(INBOX + "/" + id + "/prescription").cookie(fartherPharmacist.cookies())).andExpect(status().isNotFound());
        mvc.perform(get(INBOX).cookie(pharmacist.cookies())).andExpect(jsonPath("$[0].patientPhone").value(PATIENT_PHONE));
        postAs(patient, URL + "/" + id + "/confirm-pickup", purchase(requested, 2))
            .andExpect(status().isConflict());
        postAs(pharmacist, INBOX + "/" + id + "/picked-up", null)
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COLLECTED"));
        mvc.perform(get(INBOX + "/" + id + "/prescription").cookie(pharmacist.cookies())).andExpect(status().isNotFound());
        postAs(patient, URL + "/" + id + "/confirm-pickup", purchase(requested, 3))
            .andExpect(status().isBadRequest());
        for (int attempt = 0; attempt < 2; attempt++) {
            postAs(patient, URL + "/" + id + "/confirm-pickup", purchase(requested, 2))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.purchases[0].restocked").value(true));
        }
        assertEquals(0, BigDecimal.valueOf(4).compareTo(db.queryForObject("""
            SELECT remaining_quantity FROM user_medicines WHERE id = ?
            """, BigDecimal.class, refill)));
    }

    @Test
    void searchWidensAndExpiredHoldsCannotBlockAnotherPatient() throws Exception {
        Account first = account("First patient"), second = account("Second patient"), near = account("Near shop"),
            far = account("Far shop"), distant = account("Distant shop");
        UUID nearId = shop(near, "Near", "90.405", true);
        shop(far, "Far", "90.435", true);
        shop(distant, "Distant", "90.474", true);
        UUID product = catalog("Demo One Supply", ingredient("Demo Supply Ingredient"), 1, false, false);
        UUID firstRequest = UUID.randomUUID(), secondRequest = UUID.randomUUID();
        create(first, firstRequest, null, single(product, 1)).andExpect(jsonPath("$.invitedCount").value(1));
        mvc.perform(get(INBOX).cookie(far.cookies())).andExpect(jsonPath("$").isEmpty());
        postAs(first, URL + "/" + firstRequest + "/allow-alternatives", null)
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].allowAlternative").value(true));
        makeRoundDue(firstRequest);
        service.tick(firstRequest);
        mvc.perform(get(URL + "/" + firstRequest).cookie(first.cookies()))
            .andExpect(jsonPath("$.radiusKm").value(5)).andExpect(jsonPath("$.invitedCount").value(2));
        makeRoundDue(firstRequest);
        service.tick(firstRequest);
        mvc.perform(get(URL + "/" + firstRequest).cookie(first.cookies()))
            .andExpect(jsonPath("$.radiusKm").value(10)).andExpect(jsonPath("$.invitedCount").value(3));

        create(second, secondRequest, null, single(product, 1)).andExpect(status().isCreated());
        reply(near, firstRequest, offer(product, product, 1)).andExpect(status().isOk());
        reply(near, secondRequest, offer(product, product, 1)).andExpect(status().isOk());
        String reserve = "{\"pharmacyId\":\"" + nearId + "\"}";
        postAs(first, URL + "/" + firstRequest + "/reserve", reserve).andExpect(status().isOk());
        postAs(second, URL + "/" + secondRequest + "/reserve", reserve).andExpect(status().isConflict());

        db.update("UPDATE medicine_urgent_requests SET hold_until = clock_timestamp() - interval '1 minute' WHERE id = ?",
            firstRequest);
        service.tick(firstRequest);
        mvc.perform(get(URL + "/" + firstRequest).cookie(first.cookies())).andExpect(jsonPath("$.status").value("EXPIRED"));
        postAs(near, INBOX + "/" + firstRequest + "/picked-up", null).andExpect(status().isConflict());
        postAs(second, URL + "/" + secondRequest + "/reserve", reserve).andExpect(status().isOk());
        postAs(second, URL + "/" + secondRequest + "/cancel", null).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get(INBOX).cookie(near.cookies())).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void simultaneousReservationsForTheSamePharmacyAndProductProduceOneHold() throws Exception {
        Account patientA = null;
        Account patientB = null;
        Account owner = null;
        UUID pharmacy = null;
        UUID ingredient = null;
        UUID medicine = null;
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        try {
            patientA = account("Concurrent patient A");
            patientB = account("Concurrent patient B");
            owner = account("Concurrent pharmacy");
            pharmacy = shop(owner, "Concurrent demo shop", "90.404", true);
            ingredient = ingredient("Concurrent synthetic ingredient");
            medicine = catalog("Concurrent synthetic supply", ingredient, 1, false, false);
            create(patientA, first, null, single(medicine, 1)).andExpect(status().isCreated());
            create(patientB, second, null, single(medicine, 1)).andExpect(status().isCreated());
            reply(owner, first, offer(medicine, medicine, 1)).andExpect(status().isOk());
            reply(owner, second, offer(medicine, medicine, 1)).andExpect(status().isOk());

            Account firstPatient = patientA;
            Account secondPatient = patientB;
            String body = "{\"pharmacyId\":\"" + pharmacy + "\"}";
            var start = new CountDownLatch(1);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var a = pool.submit(() -> {
                    start.await();
                    return postAs(firstPatient, URL + "/" + first + "/reserve", body).andReturn().getResponse().getStatus();
                });
                var b = pool.submit(() -> {
                    start.await();
                    return postAs(secondPatient, URL + "/" + second + "/reserve", body).andReturn().getResponse().getStatus();
                });
                start.countDown();
                assertEquals(List.of(200, 409), java.util.stream.Stream
                    .of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS)).sorted().toList());
            }
            assertEquals(1, db.queryForObject("""
                SELECT count(*) FROM medicine_urgent_holds WHERE pharmacy_id = ? AND medicine_id = ?
                """, Integer.class, pharmacy, medicine));
        } finally {
            db.update("DELETE FROM medicine_urgent_requests WHERE id IN (?, ?)", first, second);
            if (pharmacy != null) db.update("DELETE FROM medicine_pharmacies WHERE id = ?", pharmacy);
            if (medicine != null) {
                db.update("DELETE FROM medicine_catalog_ingredients WHERE medicine_id = ?", medicine);
                db.update("DELETE FROM medicine_catalog WHERE id = ?", medicine);
            }
            if (ingredient != null) db.update("DELETE FROM medicine_ingredients WHERE id = ?", ingredient);
            for (Account account : new Account[] { patientA, patientB, owner }) {
                if (account != null) db.update("DELETE FROM users WHERE id = ?", account.id());
            }
        }
    }

    private void makeRoundDue(UUID id) {
        db.update("UPDATE medicine_urgent_requests SET next_round_at = clock_timestamp() - interval '1 second' WHERE id = ?", id);
    }

    private ResultActions create(Account actor, UUID id, UUID rx, String items) throws Exception {
        String body = """
            {"eventId":"%s","latitude":23.700000,"longitude":90.400000,"prescriptionId":%s,"items":%s}
            """.formatted(id, quote(rx), items);
        return postAs(actor, URL, body);
    }

    private ResultActions postAs(Account actor, String path, String body) throws Exception {
        var request = post(path).cookie(actor.cookies()).with(csrf());
        if (body != null) request.contentType("application/json").content(body);
        return mvc.perform(request);
    }

    private ResultActions reply(Account actor, UUID request, String... offers) throws Exception {
        return mvc.perform(put(INBOX + "/" + request + "/reply").cookie(actor.cookies()).with(csrf())
            .contentType("application/json").content("{\"items\":[" + String.join(",", offers) + "]}"));
    }

    private String lines(UUID first, UUID second, UUID refill) {
        return "[" + line(first, 3, true, refill) + "," + line(second, 1, false, null) + "]";
    }

    private String single(UUID medicine, int quantity) {
        return "[" + line(medicine, quantity, false, null) + "]";
    }

    private String line(UUID product, int quantity, boolean alternative, UUID refill) {
        return """
            {"medicineId":"%s","quantity":%s,"allowAlternative":%s,"userMedicineId":%s}
            """.formatted(product, quantity, alternative, quote(refill));
    }

    private String offer(UUID requested, UUID offered, int quantity) {
        return """
            {"requestedId":"%s","offeredId":%s,"quantity":%s}
            """.formatted(requested, quote(offered), quantity);
    }

    private String purchase(UUID requested, int quantity) {
        return """
            {"items":[{"requestedId":"%s","quantity":%s}]}
            """.formatted(requested, quantity);
    }

    private String quote(UUID id) { return id == null ? "null" : "\"" + id + "\""; }

    private UUID ingredient(String label) {
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO medicine_ingredients (id, name) VALUES (?, ?)", id, label);
        return id;
    }

    private UUID catalog(String name, UUID ingredient, int strength, boolean rx, boolean controlled) {
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO medicine_catalog (id, brand_name, manufacturer, form, mrp, prescription_only, controlled_medicine)
            VALUES (?, ?, 'Synthetic supplier', 'TABLET', 10, ?, ?)
            """, id, name, rx, controlled);
        db.update("INSERT INTO medicine_catalog_ingredients VALUES (?, ?, ?, 'mg')", id, ingredient, strength);
        return id;
    }

    private UUID refill(Account patient, UUID product, int remaining) {
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO user_medicines (id, user_id, medicine_id, dose_quantity, dose_unit,
                dose_pattern, start_date, created_by, remaining_quantity)
            VALUES (?, ?, ?, 1, 'tablet', '1+0+1', ?, ?, ?)
            """, id, patient.id(), product, LocalDate.now(ZoneId.of("Asia/Dhaka")), patient.id(), remaining);
        return id;
    }

    private UUID prescription(Account patient) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", bytes);
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO medicine_prescriptions (id, user_id, doctor_name, prescription_date, image, image_type)
            VALUES (?, ?, 'Synthetic Doctor', CURRENT_DATE, ?, 'image/png')
            """, id, patient.id(), bytes.toByteArray());
        return id;
    }

    private UUID shop(Account owner, String name, String longitude, boolean open) {
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO medicine_pharmacies (id, owner_id, shop_name, owner_name, phone, phone_verified_at,
                phone_verification_mode, address, latitude, longitude, licence_number, licence_image, licence_content_type,
                discount_percent, status, hours_override, override_until)
            VALUES (?, ?, ?, 'Demo owner', '+8801712345678', clock_timestamp(), 'DEMO', 'Synthetic address', 23.7, ?,
                'SYNTHETIC', ?, 'image/png', 10, 'APPROVED', ?, clock_timestamp() + interval '1 day')
            """, id, owner.id(), name, new BigDecimal(longitude), new byte[]{1}, open ? "LATE" : "CLOSED");
        return id;
    }

    private Account account(String name) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = "Urgent-Test-Password-2026!";
        var account = users.create(name, email, PATIENT_PHONE, passwords.encode(password), true);
        var cookies = mvc.perform(post("/api/v1/auth/login").with(csrf()).with(request -> {
                request.setRemoteAddr("192.0.2." + (100 + TEST_IP.incrementAndGet()));
                return request;
            }).contentType("application/json")
            .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getCookies();
        return new Account(account, cookies);
    }

    private record Account(UUID id, Cookie[] cookies) {}
}
