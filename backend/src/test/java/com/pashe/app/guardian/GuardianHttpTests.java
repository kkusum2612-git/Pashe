package com.pashe.app.guardian;
import java.util.UUID;
import jakarta.servlet.http.Cookie;
import com.pashe.app.identity.*;
import com.pashe.app.guardian.incident.IncidentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
@SpringBootTest(properties="pashe.guardian.scheduling-enabled=false")
@AutoConfigureMockMvc
@Transactional
class GuardianHttpTests {
 @Autowired MockMvc mvc; @Autowired UserService users; @Autowired PasswordEncoder passwords; @Autowired AuthService auth; @Autowired IncidentService incidents;
 @Test void requiresAuthenticationCsrfOwnershipAndLiveSession() throws Exception {
  mvc.perform(get("/api/v1/guardian/incidents")).andExpect(status().isUnauthorized());
  String email=UUID.randomUUID()+"@example.test",password="Guardian-Test-2026!";
  UUID owner=users.create("Synthetic owner",email,"01712345678",passwords.encode(password),true);
  var cookie=mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType("application/json").content("{\"email\":\""+email+"\",\"password\":\""+password+"\"}")).andExpect(status().isOk()).andReturn().getResponse().getCookies();
  mvc.perform(post("/api/v1/guardian/sos/requests").cookie(cookie).contentType("application/json").content("{\"idempotencyKey\":\""+UUID.randomUUID()+"\"}")).andExpect(status().isForbidden());
  UUID other=users.create("Synthetic other",UUID.randomUUID()+"@example.test","01712345678","not-a-login-hash",true);
  var pending=incidents.start(other,UUID.randomUUID(),null);
  mvc.perform(get("/api/v1/guardian/sos/requests/"+pending.id()).cookie(cookie)).andExpect(status().isNotFound());
  mvc.perform(post("/api/v1/guardian/sos/requests/"+pending.id()+"/cancel").cookie(cookie).with(csrf())).andExpect(status().isNotFound());
  mvc.perform(get("/api/v1/guardian/incidents?page=-1").cookie(cookie)).andExpect(status().isBadRequest());
  mvc.perform(post("/api/v1/guardian/location").cookie(cookie).with(csrf()).contentType("application/json").content("{\"latitude\":91,\"longitude\":0,\"accuracy\":1,\"observedAt\":\""+java.time.Instant.now()+"\"}")).andExpect(status().isBadRequest());
  mvc.perform(get("/api/v1/guardian/preferences").cookie(cookie)).andExpect(status().isOk()).andExpect(jsonPath("$.nearbyOptIn").value(false));
  mvc.perform(post("/api/v1/auth/logout").cookie(cookie).with(csrf())).andExpect(status().isNoContent());
  mvc.perform(get("/api/v1/guardian/incidents").cookie(cookie)).andExpect(status().isUnauthorized());
 }
}
