package com.pashe.app.guardian;
import java.time.*;
import java.util.*;
import com.pashe.app.guardian.checkin.*;
import com.pashe.app.guardian.incident.IncidentRepository;
import com.pashe.app.identity.UserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(properties="pashe.guardian.scheduling-enabled=false") @Transactional
class CheckInTests {
 @Autowired CheckInService service;@Autowired CheckInRepository repo;@Autowired IncidentRepository incidents;@Autowired UserService users;@MockitoBean Clock clock;
 Instant now=Instant.parse("2026-11-18T02:00:00Z");UUID user;
 @BeforeEach void setup(){when(clock.instant()).thenReturn(now);user=users.create("Synthetic check-in",UUID.randomUUID()+"@example.test","01712345678","not-a-login-hash",true);}
 @Test void onTimeAndDuplicateCompletion(){service.save(user,new CheckInService.Settings(true,"09:00","Asia/Dhaka",15));var o=service.today(user).getFirst();assertEquals(Instant.parse("2026-11-18T03:15:00Z"),o.deadlineAt());service.complete(user,o.id());service.complete(user,o.id());when(clock.instant()).thenReturn(o.deadlineAt());service.miss(o.id());assertEquals("CHECKED_IN",repo.occurrence(o.id()).orElseThrow().state());assertTrue(incidents.active(user).isEmpty());}
 @Test void missedAtBoundaryCreatesOnceAndLinksCatchup(){service.save(user,new CheckInService.Settings(true,"09:00","Asia/Dhaka",15));var o=service.today(user).getFirst();when(clock.instant()).thenReturn(o.deadlineAt());assertThrows(ResponseStatusException.class,()->service.complete(user,o.id()));service.miss(o.id());service.miss(o.id());var incident=incidents.active(user).orElseThrow();assertEquals("MISSED_CHECK_IN",incident.trigger());assertNull(incident.actor());when(clock.instant()).thenReturn(now.plus(Duration.ofDays(3)));service.materialize(o.scheduleId());for(var missed:repo.due(clock.instant()))service.miss(missed.id());assertEquals(incident.id(),incidents.active(user).orElseThrow().id());}
 @Test void disableCancelsPendingAndTimezoneValidates(){service.save(user,new CheckInService.Settings(true,"09:00","Asia/Dhaka",15));var o=service.today(user).getFirst();service.save(user,new CheckInService.Settings(false,"10:00","Asia/Dhaka",20));when(clock.instant()).thenReturn(o.deadlineAt());service.miss(o.id());assertEquals("CANCELED",repo.occurrence(o.id()).orElseThrow().state());assertTrue(incidents.active(user).isEmpty());assertThrows(ResponseStatusException.class,()->service.save(user,new CheckInService.Settings(true,"09:00","Unknown/Zone",15)));}
 @Test void dstGapUsesFirstValidOffset(){when(clock.instant()).thenReturn(Instant.parse("2026-03-08T05:00:00Z"));service.save(user,new CheckInService.Settings(true,"02:30","America/New_York",15));assertEquals(Instant.parse("2026-03-08T07:30:00Z"),service.today(user).getFirst().dueAt());}
}
