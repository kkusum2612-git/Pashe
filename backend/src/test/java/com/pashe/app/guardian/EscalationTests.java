package com.pashe.app.guardian;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import com.pashe.app.guardian.incident.*;
import com.pashe.app.guardian.carecircle.CareCircleService;
import com.pashe.app.identity.UserService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(properties="pashe.guardian.scheduling-enabled=false")
class EscalationTests {
 @Autowired IncidentService service;@Autowired IncidentRepository repo;@Autowired CareCircleService circle;@Autowired UserService users;@Autowired JdbcTemplate db;@Autowired PlatformTransactionManager transactions;@MockitoBean Clock clock;
 final Instant now=Instant.parse("2026-11-18T05:00:00Z");final List<UUID> fixtures=new ArrayList<>();
 @BeforeEach void setup(){when(clock.instant()).thenReturn(now);}
 UUID person(){UUID id=users.create("Synthetic responder",UUID.randomUUID()+"@example.test","01712345678","not-a-login-hash",true);fixtures.add(id);return id;}
 UUID guardian(UUID owner){UUID id=person();circle.invite(owner,users.byId(id).email(),"GUARDIAN");var m=circle.list(owner,0).stream().filter(v->v.inviteeId().equals(id)).findFirst().orElseThrow();circle.change(id,m.id(),"accept");return id;}
 void point(UUID user,double meters){service.location(user,new IncidentRepository.Point(Math.toDegrees(meters/6371000),0,5,now));}
 UUID open(UUID owner){var r=service.start(owner,UUID.randomUUID(),"Synthetic address");when(clock.instant()).thenReturn(now.plusSeconds(10));service.activate(r.id());return service.request(owner,r.id()).incidentId();}
 @Test void inclusiveRadiiPrivacyDedupAndFallback(){
  UUID owner=person(),guardian=guardian(owner),near=person(),far=person(),outside=person();point(owner,0);point(near,500);point(far,1000);point(outside,1001);
  for(UUID u:List.of(near,far,outside))service.preferences(u,new IncidentRepository.Preferences(true,false));UUID id=open(owner);
  assertEquals(1,service.alerts(guardian,0).size());assertTrue(service.alerts(near,0).isEmpty());
  when(clock.instant()).thenReturn(now.plusSeconds(70));service.advance(id);
  assertEquals(1,service.alerts(near,0).size());assertTrue(service.alerts(far,0).isEmpty());
  var restricted=service.view(near,id);assertNull(restricted.location());assertNull(restricted.pickupAddress());assertNull(restricted.passportSummary());
  when(clock.instant()).thenReturn(now.plusSeconds(130));service.advance(id);
  assertEquals(1,service.alerts(near,0).size());assertEquals(1,service.alerts(far,0).size());assertTrue(service.alerts(outside,0).isEmpty());
  when(clock.instant()).thenReturn(now.plusSeconds(190));service.advance(id);assertEquals("FALLBACK",service.view(owner,id).stage());
  var claimed=service.accept(near,service.alerts(near,0).getFirst().id());assertEquals(near,claimed.assignedResponderId());assertNotNull(claimed.location());assertEquals("Synthetic address",claimed.pickupAddress());
  service.advance(id);assertEquals("CLAIMED",service.view(owner,id).state());
 }
 @Test void staleOptOutAndRevokedNeighborsExcluded(){
  UUID owner=person(),neighbor=person();point(owner,0);point(neighbor,100);service.preferences(neighbor,new IncidentRepository.Preferences(true,false));
  circle.invite(owner,users.byId(neighbor).email(),"TRUSTED_NEIGHBOR");var m=circle.list(owner,0).getFirst();circle.change(neighbor,m.id(),"accept");circle.change(owner,m.id(),"revoke");
  UUID id=open(owner);when(clock.instant()).thenReturn(now.plusSeconds(70));service.advance(id);assertTrue(service.alerts(neighbor,0).isEmpty());
  UUID stale=person();service.preferences(stale,new IncidentRepository.Preferences(true,false));when(clock.instant()).thenReturn(now.plusSeconds(600));service.advance(id);assertTrue(service.alerts(stale,0).isEmpty());
 }
 @Test void simultaneousMembershipAcceptAndCancelPreservesConsent()throws Exception{
  UUID owner=person(),invitee=person();circle.invite(owner,users.byId(invitee).email(),"GUARDIAN");UUID membership=circle.list(owner,0).getFirst().id();
  CountDownLatch go=new CountDownLatch(1);AtomicInteger success=new AtomicInteger();
  try(var pool=Executors.newFixedThreadPool(2)){
   var first=pool.submit(()->raceChange(go,invitee,membership,"accept",success));
   var second=pool.submit(()->raceChange(go,owner,membership,"cancel",success));
   go.countDown();first.get(30,TimeUnit.SECONDS);second.get(30,TimeUnit.SECONDS);
  }
  assertEquals(1,success.get());String state=circle.list(owner,0).getFirst().status();assertTrue(Set.of("ACTIVE","CANCELED").contains(state));assertEquals(state.equals("ACTIVE"),circle.guardian(owner,invitee));
 }
 void raceChange(CountDownLatch go,UUID actor,UUID membership,String action,AtomicInteger success){try{go.await();circle.change(actor,membership,action);success.incrementAndGet();}catch(ResponseStatusException ex){assertEquals(409,ex.getStatusCode().value());}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new RuntimeException(ex);}}
 @Test void simultaneousActivationAndCancellationAtDeadlineCreatesOneIncident()throws Exception{
  UUID owner=person();var request=service.start(owner,UUID.randomUUID(),null);when(clock.instant()).thenReturn(now.plusSeconds(10));
  CountDownLatch go=new CountDownLatch(1);
  try(var pool=Executors.newFixedThreadPool(2)){
   var activation=pool.submit(()->{try{go.await();service.activate(request.id());}catch(InterruptedException ex){throw new RuntimeException(ex);}});
   var cancel=pool.submit(()->{try{go.await();assertEquals(409,assertThrows(ResponseStatusException.class,()->service.cancel(owner,request.id())).getStatusCode().value());}catch(InterruptedException ex){throw new RuntimeException(ex);}});
   go.countDown();activation.get(30,TimeUnit.SECONDS);cancel.get(30,TimeUnit.SECONDS);
  }
  service.activate(request.id());assertEquals("ACTIVATED",service.request(owner,request.id()).status());assertEquals(1,service.list(owner,0).size());
 }
 @Test void simultaneousAcceptHasExactlyOneWinner()throws Exception{
  UUID owner=person(),one=guardian(owner),two=guardian(owner);UUID incident=open(owner);UUID a=service.alerts(one,0).getFirst().id(),b=service.alerts(two,0).getFirst().id();
  CountDownLatch ready=new CountDownLatch(2),go=new CountDownLatch(1);AtomicInteger winners=new AtomicInteger(),conflicts=new AtomicInteger();
  try(var pool=Executors.newFixedThreadPool(2)){
   var futures=new ArrayList<Future<?>>();
   for(var entry:Map.of(one,a,two,b).entrySet())futures.add(pool.submit(()->{ready.countDown();try{go.await();service.accept(entry.getKey(),entry.getValue());winners.incrementAndGet();}catch(ResponseStatusException ex){if(ex.getStatusCode().value()==409)conflicts.incrementAndGet();else throw ex;}catch(InterruptedException e){Thread.currentThread().interrupt();throw new RuntimeException(e);}}));
   assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();for(var f:futures)f.get(30,TimeUnit.SECONDS);
  }
  assertEquals(1,winners.get());assertEquals(1,conflicts.get());assertEquals(1,db.queryForObject("SELECT count(*) FROM sos_timeline WHERE incident_id=? AND kind='RESPONDER_ASSIGNED'",Integer.class,incident));
 }
 @AfterEach void cleanup(){new TransactionTemplate(transactions).executeWithoutResult(status->{for(UUID user:fixtures){db.update("DELETE FROM notification_outbox WHERE incident_id IN (SELECT id FROM sos_incidents WHERE care_recipient_id=?)",user);db.update("DELETE FROM sos_alerts WHERE incident_id IN (SELECT id FROM sos_incidents WHERE care_recipient_id=?)",user);db.update("DELETE FROM sos_timeline WHERE incident_id IN (SELECT id FROM sos_incidents WHERE care_recipient_id=?)",user);db.update("DELETE FROM sos_request_events WHERE request_id IN (SELECT id FROM sos_requests WHERE care_recipient_id=?)",user);db.update("DELETE FROM sos_requests WHERE care_recipient_id=?",user);db.update("DELETE FROM sos_incidents WHERE care_recipient_id=?",user);db.update("DELETE FROM care_circle_events WHERE membership_id IN (SELECT id FROM care_circle_memberships WHERE care_recipient_id=? OR invitee_id=?)",user,user);db.update("DELETE FROM care_circle_memberships WHERE care_recipient_id=? OR invitee_id=?",user,user);db.update("DELETE FROM guardian_locations WHERE user_id=?",user);db.update("DELETE FROM guardian_preferences WHERE user_id=?",user);}for(UUID user:fixtures)db.update("DELETE FROM users WHERE id=?",user);});}
}
