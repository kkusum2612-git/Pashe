
package com.pashe.app.medicine.pharmacy;

import com.pashe.app.identity.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("dev")
@AutoConfigureMockMvc
@Transactional
class PharmacyApplicationIntegrationTests {
    private static final String APP = "/api/v1/medicine/pharmacies/application";
    private static final String ADMIN = "/api/v1/admin/medicine-pharmacies";
    private static final AtomicInteger TEST_IP = new AtomicInteger();

    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwords;
    @Autowired private JdbcTemplate db;

    @Test
    void keepsTheLicencePrivateAndReopensReviewOnLicenceChanges() throws Exception {
        var owner = account();
        var other = account();
        var admin = account();
        db.update("INSERT INTO user_roles(user_id, role_id) SELECT ?, id FROM roles WHERE name = 'ADMIN'", admin.id());

        save(owner, "SYNTHETIC-001", true)
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"))
            .andExpect(jsonPath("$.phoneVerified").value(false));
        UUID pharmacy = db.queryForObject("SELECT id FROM medicine_pharmacies WHERE owner_id = ?", UUID.class, owner.id());
        String review = ADMIN + "/" + pharmacy + "/review";

        mvc.perform(get(APP + "/licence").cookie(owner.cookies()))
            .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
            .andExpect(header().string("Cache-Control", "no-store, private"));
        mvc.perform(get(APP + "/licence").cookie(other.cookies())).andExpect(status().isNotFound());
        mvc.perform(get(ADMIN + "/" + pharmacy + "/licence").cookie(other.cookies())).andExpect(status().isForbidden());
        mvc.perform(get(ADMIN + "/" + pharmacy + "/licence").cookie(admin.cookies())).andExpect(status().isOk());

        mvc.perform(post(review).cookie(admin.cookies()).with(csrf()).contentType("application/json")
                .content("{\"status\":\"REJECTED\",\"reason\":\"Fixture licence needs an update\"}"))
            .andExpect(status().isNoContent());
        mvc.perform(get(APP).cookie(owner.cookies()))
            .andExpect(jsonPath("$.status").value("REJECTED"))
            .andExpect(jsonPath("$.reviewReason").value("Fixture licence needs an update"));
        save(owner, "SYNTHETIC-001", false)
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        mvc.perform(post(review).cookie(admin.cookies()).with(csrf()).contentType("application/json")
                .content("{\"status\":\"APPROVED\"}"))
            .andExpect(status().isNoContent());
        save(owner, "SYNTHETIC-002", false).andExpect(status().isBadRequest());
        save(owner, "SYNTHETIC-002", true)
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void publishesOnlyApprovedVerifiedShopsAndShowsDiscountedOrUnconfirmedStock() throws Exception {
        var owner = account();
        var viewer = account();
        var admin = account();
        db.update("INSERT INTO user_roles(user_id, role_id) SELECT ?, id FROM roles WHERE name = 'ADMIN'", admin.id());
        save(owner, "SYNTHETIC-010", true).andExpect(status().isOk());
        UUID pharmacy = db.queryForObject("SELECT id FROM medicine_pharmacies WHERE owner_id = ?", UUID.class, owner.id());
        String directory = "/api/v1/medicine/pharmacies";
        mvc.perform(get(directory).cookie(viewer.cookies())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(APP + "/hours").cookie(owner.cookies())).andExpect(status().isNotFound());
        mvc.perform(post(ADMIN + "/" + pharmacy + "/review").cookie(admin.cookies()).with(csrf())
            .contentType("application/json").content("{\"status\":\"APPROVED\"}")).andExpect(status().isNoContent());
        mvc.perform(get(directory).cookie(viewer.cookies())).andExpect(jsonPath("$").isEmpty());
        mvc.perform(put(APP + "/hours").cookie(owner.cookies()).with(csrf()).contentType("application/json")
                .content("{\"hours\":[{\"weekday\":5,\"opensAt\":\"19:00\",\"closesAt\":\"02:00\"}]}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.hours[0].weekday").value(5));

        String result = mvc.perform(post(APP + "/demo-phone").cookie(owner.cookies()).with(csrf()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String code = com.jayway.jsonpath.JsonPath.read(result, "$.demoCode");
        String answer = "{\"code\":\"" + code + "\"}";
        mvc.perform(post(APP + "/demo-phone/confirm").cookie(viewer.cookies()).with(csrf()).contentType("application/json")
                .content(answer)).andExpect(status().isNotFound());
        mvc.perform(post(APP + "/demo-phone/confirm").cookie(owner.cookies()).with(csrf()).contentType("application/json")
                .content(answer)).andExpect(status().isNoContent());
        mvc.perform(post(APP + "/demo-phone/confirm").cookie(owner.cookies()).with(csrf()).contentType("application/json")
                .content(answer)).andExpect(status().isConflict());
        mvc.perform(get(directory).cookie(viewer.cookies())).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].demoVerification").value(true));

        UUID medicine = UUID.randomUUID(), ingredient = UUID.randomUUID();
        db.update("INSERT INTO medicine_catalog (id, brand_name, manufacturer, form, mrp) VALUES (?, 'Synthetic Rx', 'Demo', 'TABLET', 100)", medicine);
        db.update("INSERT INTO medicine_ingredients (id, name) VALUES (?, 'Synthetic stock ingredient')", ingredient);
        db.update("INSERT INTO medicine_catalog_ingredients VALUES (?, ?, 10, 'mg')", medicine, ingredient);
        String stock = APP + "/stock/" + medicine;
        mvc.perform(put(stock).cookie(viewer.cookies()).with(csrf()).contentType("application/json")
                .content("{\"status\":\"LOW\"}")).andExpect(status().isNotFound());
        mvc.perform(put(stock).cookie(owner.cookies()).with(csrf()).contentType("application/json")
                .content("{\"status\":\"LOW\"}")).andExpect(status().isNoContent());
        mvc.perform(get(directory + "/" + pharmacy + "/stock").cookie(viewer.cookies()))
            .andExpect(jsonPath("$[0].status").value("LOW"))
            .andExpect(jsonPath("$[0].estimatedPrice").value(90.0));
        db.update("UPDATE medicine_pharmacy_stock SET updated_at = clock_timestamp() - interval '8 days' WHERE pharmacy_id = ?", pharmacy);
        mvc.perform(get(directory + "/" + pharmacy + "/stock").cookie(viewer.cookies()))
            .andExpect(jsonPath("$[0].status").value("UNCONFIRMED"));
        mvc.perform(put(stock).cookie(owner.cookies()).with(csrf()).contentType("application/json")
                .content("{\"status\":\"IN_STOCK\",\"priceOverride\":72.50}")).andExpect(status().isNoContent());
        mvc.perform(get(directory + "/" + pharmacy + "/stock").cookie(viewer.cookies()))
            .andExpect(jsonPath("$[0].estimatedPrice").value(72.5));

        mvc.perform(post(ADMIN + "/" + pharmacy + "/review").cookie(admin.cookies()).with(csrf())
                .contentType("application/json").content("{\"status\":\"SUSPENDED\",\"reason\":\"Fixture suspension\"}"))
            .andExpect(status().isNoContent());
        mvc.perform(get(directory + "/" + pharmacy + "/stock").cookie(viewer.cookies())).andExpect(status().isNotFound());
        mvc.perform(get(directory).cookie(viewer.cookies())).andExpect(jsonPath("$").isEmpty());
    }

    private org.springframework.test.web.servlet.ResultActions save(Account account, String licence, boolean image)
            throws Exception {
        String profile = """
            {"shopName":"Synthetic Pharmacy","ownerName":"Synthetic Owner","phone":"01712345678",
             "address":"Synthetic Address","latitude":23.700001,"longitude":90.400001,
             "licenceNumber":"%s","discountPercent":10}
            """.formatted(licence);
        var request = multipart(HttpMethod.PUT, APP)
            .file(new MockMultipartFile("profile", "profile.json", "application/json",
                profile.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        if (image) {
            var picture = new ByteArrayOutputStream();
            ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", picture);
            request.file(new MockMultipartFile("licence", "synthetic.png", "image/png", picture.toByteArray()));
        }
        return mvc.perform(request.cookie(account.cookies()).with(csrf()));
    }

    private Account account() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String password = "Synthetic-Pharmacy-Test-2026!";
        var account = users.create("Synthetic Pharmacy User", email, "01712345678", passwords.encode(password), true);
        var cookies = mvc.perform(post("/api/v1/auth/login").with(csrf()).with(request -> {
                request.setRemoteAddr("203.0.113." + TEST_IP.incrementAndGet());
                return request;
            }).contentType("application/json")
            .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getCookies();
        return new Account(account, cookies);
    }

    private record Account(UUID id, Cookie[] cookies) {}
}
