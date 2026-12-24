package com.pashe.app.blood.contact;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BloodContactIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;

    private static String requester(UUID request) { return "/api/v1/blood/requests/" + request + "/contacts"; }
    private static String donor(UUID request) { return "/api/v1/blood/donor-alerts/" + request + "/contacts"; }

    @Test void listsOnlyAcceptedDonorsAndRequiresExplicitConsentAndOwnership() throws Exception {
        Fixture f = fixture();
        mvc.perform(get(requester(f.request))).andExpect(status().isUnauthorized());
        read(requester(f.request), f.owner)
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.sharingEnabled").value(false))
                .andExpect(jsonPath("$.contacts", hasSize(2)))
                .andExpect(jsonPath("$.contacts[*].phone", everyItem(nullValue())));
        read(donor(f.request), f.first).andExpect(status().isOk())
                .andExpect(jsonPath("$.contacts[0].name").value(nullValue()));
        read(donor(f.request), f.pending).andExpect(status().isNotFound());
        read(donor(f.request), f.declined).andExpect(status().isNotFound());
        read(requester(f.request), f.first).andExpect(status().isNotFound());
        read(requester(f.request), f.stranger).andExpect(status().isNotFound());
        read(donor(f.request), f.stranger).andExpect(status().isNotFound());
        change(donor(f.request), f.pending, true).andExpect(status().isNotFound());
        change(requester(f.request), f.stranger, true).andExpect(status().isNotFound());
        // Exercise actual cookie authentication for the browser's CSRF contract.
        // The mocked JWT post-processor is suitable for record ownership tests,
        // but not for determining whether a browser login cookie requires CSRF.
        String password = "Contact-Test-2026!";
        db.update("UPDATE users SET password_hash=? WHERE id=?", passwords.encode(password), f.owner);
        db.update("INSERT INTO user_roles(user_id, role_id) SELECT ?, id FROM roles WHERE name='USER'", f.owner);
        var cookies = mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType("application/json")
                .content("{\"email\":\"" + f.owner + "@example.invalid\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookies();
        mvc.perform(put(requester(f.request)).cookie(cookies)
                .contentType("application/json").content("{\"enabled\":true}")).andExpect(status().isForbidden());
        read(requester(f.request), f.owner).andExpect(jsonPath("$.sharingEnabled").value(false));
        mvc.perform(put(requester(f.request)).cookie(cookies).with(csrf())
                .contentType("application/json").content("{}")).andExpect(status().isBadRequest());
        mvc.perform(put(requester(f.request)).cookie(cookies).with(csrf())
                .contentType("application/json").content("{\"enabled\":true}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.sharingEnabled").value(true));
        read(donor(f.request), f.first).andExpect(jsonPath("$.contacts[0].name").value("Test requester"))
                .andExpect(jsonPath("$.contacts[0].phone").value("01700000001"));
        read(donor(f.request), f.second).andExpect(jsonPath("$.contacts[0].phone").value("01700000001"));
        // Donor consent is independent; requester sharing does not expose donor details.
        read(requester(f.request), f.owner).andExpect(jsonPath("$.contacts[*].phone", everyItem(nullValue())));
        change(donor(f.request), f.first, true).andExpect(status().isOk());
        change(donor(f.request), f.second, true).andExpect(status().isOk());
        read(requester(f.request), f.owner)
                .andExpect(jsonPath("$.contacts[*].name", containsInAnyOrder("Test first", "Test second")))
                .andExpect(jsonPath("$.contacts[*].phone", containsInAnyOrder("01700000002", "01700000003")))
                .andExpect(jsonPath("$.contacts[0].email").doesNotExist());
        change(donor(f.request), f.first, false).andExpect(status().isOk());
        read(requester(f.request), f.owner)
                .andExpect(jsonPath("$.contacts[*].phone", containsInAnyOrder(nullValue(), is("01700000003"))));
        change(requester(f.request), f.owner, false).andExpect(status().isOk());
        read(donor(f.request), f.second).andExpect(jsonPath("$.contacts[0].phone").value(nullValue()));
    }

    @Test void redactsConfirmedAndExpiredContactsWithoutRemovingAcceptedDonors() throws Exception {
        Fixture f = fixture();
        change(requester(f.request), f.owner, true).andExpect(status().isOk());
        change(donor(f.request), f.first, true).andExpect(status().isOk());
        change(donor(f.request), f.second, true).andExpect(status().isOk());
        db.update("""
            INSERT INTO blood_donation_records(id, request_id, donor_user_id, confirmation_code,
                confirmed_at, donation_date, donor_name, donor_blood_group, hospital_name)
            VALUES (?, ?, ?, ?, clock_timestamp(), CURRENT_DATE, 'Test first', 'O+', 'Test hospital')
            """, UUID.randomUUID(), f.request, f.first, UUID.randomUUID());
        db.update("UPDATE blood_requests SET confirmed_units=1 WHERE id=?", f.request);
        read(donor(f.request), f.first).andExpect(jsonPath("$.canShare").value(false))
                .andExpect(jsonPath("$.contacts[0].phone").value(nullValue()));
        change(donor(f.request), f.first, true).andExpect(status().isNotFound());
        read(requester(f.request), f.owner).andExpect(jsonPath("$.contacts", hasSize(2)))
                .andExpect(jsonPath("$.contacts[*].confirmed", containsInAnyOrder(true, false)))
                .andExpect(jsonPath("$.contacts[*].phone", containsInAnyOrder(nullValue(), is("01700000003"))));
        read(donor(f.request), f.second).andExpect(jsonPath("$.contacts[0].phone").value("01700000001"));
        // Test the real deadline even if the scheduler has not changed ACTIVE to EXPIRED.
        db.update("UPDATE blood_requests SET created_at=clock_timestamp()-interval '1 day', expires_at=clock_timestamp()-interval '1 second' WHERE id=?", f.request);
        read(requester(f.request), f.owner).andExpect(jsonPath("$.canShare").value(false))
                .andExpect(jsonPath("$.contacts[*].phone", everyItem(nullValue())));
        read(donor(f.request), f.second).andExpect(jsonPath("$.contacts[0].phone").value(nullValue()));
        change(requester(f.request), f.owner, true).andExpect(status().isNotFound());
    }

    @Test void handlesMissingPhonesAndClosedRequests() throws Exception {
        Fixture f = fixture();
        change(requester(f.request), f.owner, true).andExpect(status().isOk());
        change(donor(f.request), f.first, true).andExpect(status().isOk());
        db.update("UPDATE users SET phone_number=NULL WHERE id=?", f.first);
        read(requester(f.request), f.owner)
                .andExpect(jsonPath("$.contacts[*].name", containsInAnyOrder(is("Test first"), nullValue())))
                .andExpect(jsonPath("$.contacts[*].phone", everyItem(nullValue())));
        db.update("UPDATE blood_requests SET status='FULFILLED', confirmed_units=2 WHERE id=?", f.request);
        read(requester(f.request), f.owner).andExpect(jsonPath("$.contacts[*].name", everyItem(nullValue())));
        read(donor(f.request), f.first).andExpect(jsonPath("$.contacts[0].name").value(nullValue()));
    }

    private ResultActions read(String path, UUID actor) throws Exception {
        return mvc.perform(get(path).with(jwt().jwt(j -> j.subject(actor.toString()))));
    }

    private ResultActions change(String path, UUID actor, boolean enabled) throws Exception {
        return mvc.perform(put(path).with(jwt().jwt(j -> j.subject(actor.toString()))).with(csrf())
                .contentType("application/json").content("{\"enabled\":" + enabled + "}"));
    }

    private record Fixture(UUID request, UUID owner, UUID first, UUID second, UUID pending, UUID declined, UUID stranger) {}

    private Fixture fixture() {
        UUID owner = user("Test requester", "01700000001"), first = user("Test first", "01700000002");
        UUID second = user("Test second", "01700000003"), pending = user("Test pending", "01700000004");
        UUID declined = user("Test declined", "01700000005"), stranger = user("Test stranger", "01700000006");
        UUID request = UUID.randomUUID();
        db.update("""
            INSERT INTO blood_requests(id, requester_user_id, blood_group, required_units, hospital_name,
                urgency, expires_at, accepted_donors_count)
            VALUES (?, ?, 'O+', 2, 'Test hospital', 'URGENT', clock_timestamp()+interval '1 hour', 2)
            """, request, owner);
        for (UUID id : new UUID[]{first, second, pending, declined}) {
            db.update("INSERT INTO blood_donor_profiles(user_id, blood_group, area) VALUES (?, 'O+', 'Test area')", id);
            String status = id.equals(pending) ? "PENDING" : id.equals(declined) ? "DECLINED" : "ACCEPTED";
            db.update("""
                INSERT INTO blood_donor_alerts(request_id, donor_user_id, distance_km, response_status, responded_at)
                VALUES (?, ?, 1, ?, CASE WHEN ? = 'PENDING' THEN NULL ELSE clock_timestamp() END)
                """, request, id, status, status);
        }
        return new Fixture(request, owner, first, second, pending, declined, stranger);
    }

    private UUID user(String name, String phone) {
        UUID id = UUID.randomUUID();
        db.update("""
            INSERT INTO users(id, full_name, email, phone_number, password_hash, email_verified)
            VALUES (?, ?, ?, ?, 'synthetic-test-hash', TRUE)
            """, id, name, id + "@example.invalid", phone);
        return id;
    }
}
