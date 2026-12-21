package com.pashe.app.guardian;
import java.time.*;
import java.util.*;
import com.pashe.app.guardian.incident.*;
import com.pashe.app.guardian.carecircle.*;
import com.pashe.app.identity.UserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(properties="pashe.guardian.scheduling-enabled=false")
@Transactional
class IncidentTests {
 @Autowired IncidentService service;@Autowired IncidentRepository repo;@Autowired UserService users;@Autowired CareCircleService circle;
 @MockitoBean Clock clock;
 @MockitoBean HealthPassportPort passport;
 Instant now=Instant.parse("2026-11-18T05:00:00Z");
 @BeforeEach void setup(){when(clock.instant()).thenReturn(now);}
 UUID person(String email){return users.create("Synthetic user",email,"01712345678","not-a-login-hash",true);}
 @Test void optionalPassportSnapshotWhitelistsFieldsAndBoundsLength(){
  UUID owner=person(UUID.randomUUID()+"@example.test");
  when(passport.emergencySummary(owner)).thenReturn(Optional.of(Map.of("bloodGroup","O+","allergies","x".repeat(600),"privateHistory","must not leave module")));
  var r=service.start(owner,UUID.randomUUID(),null);when(clock.instant()).thenReturn(now.plusSeconds(10));service.activate(r.id());
  var view=service.view(owner,service.request(owner,r.id()).incidentId());assertEquals("AVAILABLE",view.passportStatus());assertEquals(500,view.passportSummary().get("allergies").length());assertFalse(view.passportSummary().containsKey("privateHistory"));
 }
 @Test void unavailablePassportDoesNotPreventActivation(){
  UUID owner=person(UUID.randomUUID()+"@example.test");when(passport.emergencySummary(owner)).thenThrow(new IllegalStateException("Provider unavailable"));
  var r=service.start(owner,UUID.randomUUID(),null);when(clock.instant()).thenReturn(now.plusSeconds(10));service.activate(r.id());
  assertEquals("UNAVAILABLE",service.view(owner,service.request(owner,r.id()).incidentId()).passportStatus());
 }
 @Test void countdownCancellationAndIdempotency(){
  UUID user=person(UUID.randomUUID()+"@example.test"),key=UUID.randomUUID();
  var r=service.start(user,key,null);assertEquals(r.id(),service.start(user,key,null).id());
  assertEquals(now.plusSeconds(10),r.activationDeadline());
  when(clock.instant()).thenReturn(now.plusSeconds(9));service.cancel(user,r.id());
  when(clock.instant()).thenReturn(now.plusSeconds(11));service.activate(r.id());
  assertTrue(repo.active(user).isEmpty());assertEquals("CANCELED",service.request(user,r.id()).status());
 }
 @Test void durableActivationAndPrivacyWithoutSmtp(){
  UUID owner=person(UUID.randomUUID()+"@example.test"),stranger=person(UUID.randomUUID()+"@example.test");
  String guardianEmail=UUID.randomUUID()+"@example.test";UUID guardian=person(guardianEmail);
  circle.invite(owner,guardianEmail,"GUARDIAN");var membership=circle.list(owner,0).getFirst();circle.change(guardian,membership.id(),"accept");
  service.location(owner,new IncidentRepository.Point(23.81,90.41,10,now));
  var r=service.start(owner,UUID.randomUUID(),"Synthetic pickup");
  when(clock.instant()).thenReturn(now.plusSeconds(10));
  assertThrows(ResponseStatusException.class,()->service.cancel(owner,r.id()));
  service.activate(r.id());service.activate(r.id());var incident=service.request(owner,r.id()).incidentId();
  assertNotNull(incident);assertNotNull(service.view(guardian,incident).location());
  assertEquals("UNAVAILABLE",service.view(owner,incident).passportStatus());
  assertThrows(ResponseStatusException.class,()->service.view(stranger,incident));
  assertEquals(1,repo.alerts(guardian,0).size());
  circle.change(owner,membership.id(),"revoke");assertThrows(ResponseStatusException.class,()->service.view(guardian,incident));
 }
 @Test void rejectsStaleAndReplayedLocations(){
  UUID user=person(UUID.randomUUID()+"@example.test");
  var point=new IncidentRepository.Point(23.8,90.4,10,now);service.location(user,point);
  assertThrows(ResponseStatusException.class,()->service.location(user,point));
  assertThrows(ResponseStatusException.class,()->service.location(user,new IncidentRepository.Point(23.8,90.4,10,now.minusSeconds(301))));
  assertThrows(ResponseStatusException.class,()->service.location(user,new IncidentRepository.Point(91,90.4,10,now.plusSeconds(1))));
 }
 @Test void remoteUsesRecipientLocationAndRecordsActor(){
  UUID owner=person(UUID.randomUUID()+"@example.test");String email=UUID.randomUUID()+"@example.test";UUID guardian=person(email);
  circle.invite(owner,email,"GUARDIAN");var membership=circle.list(owner,0).getFirst();
  assertThrows(ResponseStatusException.class,()->service.remote(guardian,membership.id(),UUID.randomUUID()));
  circle.change(guardian,membership.id(),"accept");service.location(guardian,new IncidentRepository.Point(20,80,10,now));
  UUID key=UUID.randomUUID();var incident=service.remote(guardian,membership.id(),key);
  assertEquals(guardian,incident.triggeredBy());assertEquals("REMOTE",incident.triggerType());assertNull(incident.location());
  assertEquals(incident.id(),service.remote(guardian,membership.id(),key).id());
  circle.change(owner,membership.id(),"revoke");assertThrows(ResponseStatusException.class,()->service.remote(guardian,membership.id(),UUID.randomUUID()));
 }
}
