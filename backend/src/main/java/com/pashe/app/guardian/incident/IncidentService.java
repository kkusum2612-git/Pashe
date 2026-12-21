package com.pashe.app.guardian.incident;

import java.time.*;
import java.util.*;
import com.pashe.app.guardian.carecircle.CareCircleService;
import com.pashe.app.identity.*;
import com.pashe.app.shared.notifications.NotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class IncidentService {
 private final IncidentRepository repo;
 private final CareCircleService circle;
 private final IdentityDirectory people;
 private final NotificationService notifications;
 private final Clock clock;
 private final RateLimiter limits;
 private final long waitSeconds;
 private final ObjectProvider<HealthPassportPort> passport;
 private final ObjectMapper json;
 public IncidentService(IncidentRepository repo,CareCircleService circle,IdentityDirectory people,NotificationService notifications,Clock clock,RateLimiter limits,@Value("${pashe.guardian.stage-wait-seconds:60}") long waitSeconds,ObjectProvider<HealthPassportPort> passport,ObjectMapper json) {
  this.repo=repo;this.circle=circle;this.people=people;this.notifications=notifications;this.clock=clock;this.limits=limits;this.waitSeconds=waitSeconds;
  this.passport=passport;this.json=json;
  if(waitSeconds<1||waitSeconds>3600)throw new IllegalArgumentException("Guardian stage wait must be 1–3600 seconds");
 }
 public record RequestView(UUID id,String status,Instant activationDeadline,UUID incidentId,Instant serverNow) {}
 public record IncidentView(UUID id,UUID careRecipientId,String recipientName,UUID triggeredBy,String triggerType,String state,Instant openedAt,UUID assignedResponderId,String stage,Instant nextDeadline,IncidentRepository.Point location,String locationStatus,String pickupAddress,String passportStatus,Map<String,String> passportSummary,boolean canResolve) {}
 private RequestView requestView(IncidentRepository.Request r) { return new RequestView(r.id(),r.status(),r.deadline(),r.incidentId(),clock.instant()); }
 private IncidentRepository.Incident required(UUID id) { return repo.incident(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND)); }
 public RequestView request(UUID actor,UUID id) { var r=repo.request(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND));if(!r.recipient().equals(actor))throw new ResponseStatusException(NOT_FOUND);return requestView(r); }
 public List<RequestView> current(UUID actor) { return repo.currentRequests(actor).stream().map(this::requestView).toList(); }
 @Transactional public RequestView start(UUID actor,UUID key,String address) {
  circle.requireUser(actor);circle.lockRecipient(actor);
  var existing=repo.existingRequest(actor,key);if(existing.isPresent())return requestView(existing.get());
  limits.check("sos-start:"+actor,30);
  var request=repo.createRequest(actor,key,address,clock.instant());
  var active=repo.active(actor);if(active.isPresent()) { repo.activate(request.id(),active.get().id(),clock.instant());return requestView(repo.request(request.id()).orElseThrow()); }
  return requestView(request);
 }
 @Transactional public void cancel(UUID actor,UUID id) {
  circle.lockRecipient(actor);var r=repo.request(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND));
  if(!r.recipient().equals(actor))throw new ResponseStatusException(NOT_FOUND);
  if(!r.status().equals("COUNTDOWN") || !clock.instant().isBefore(r.deadline()))throw new ResponseStatusException(CONFLICT);
  repo.cancel(id,clock.instant());
 }
 @Transactional public void activate(UUID requestId) {
  var initial=repo.request(requestId).orElseThrow();circle.lockRecipient(initial.recipient());var r=repo.request(requestId).orElseThrow();
  if(!r.status().equals("COUNTDOWN") || clock.instant().isBefore(r.deadline()))return;
  if(people.eligible(r.recipient()).isEmpty()) { repo.cancel(r.id(),clock.instant());return; }
  var incident=open(r.recipient(),r.actor(),"SELF",r.address(),"request:"+r.id());repo.activate(r.id(),incident.id(),clock.instant());
 }
 /** Caller holds recipient lock; all trigger types share this lifecycle. */
 public IncidentRepository.Incident open(UUID recipient,UUID actor,String trigger,String address,String source) {
  circle.requireUser(recipient);
  var previous=repo.bySource(source);
  if(previous.isPresent()) { if(!previous.get().recipient().equals(recipient))throw new ResponseStatusException(CONFLICT);return previous.get(); }
  var existing=repo.active(recipient);
  if(existing.isPresent()) { repo.event(existing.get().id(),actor,"LINKED_"+trigger,clock.instant(),source);return existing.get(); }
  var incident=repo.open(recipient,actor,trigger,address,clock.instant(),waitSeconds);
  try {var provider=passport.getIfAvailable();if(provider!=null){var summary=provider.emergencySummary(recipient).orElse(Map.of());Map<String,String> safe=new LinkedHashMap<>();for(String key:List.of("bloodGroup","allergies","medications","emergencyNotes")){String value=summary.get(key);if(value!=null)safe.put(key,value.substring(0,Math.min(500,value.length())));}if(!safe.isEmpty())repo.passport(incident.id(),json.writeValueAsString(safe));}}catch(RuntimeException ignored){/* Optional integration unavailability does not prevent an SOS. */}
  repo.event(incident.id(),actor,"SOURCE_LINKED",clock.instant(),source);
  for(UUID guardian:circle.guardians(recipient))alert(incident,guardian,"GUARDIANS");
  notifications.queue(recipient,incident.id(),"INCIDENT_OPENED",false,clock.instant(),"opened:"+incident.id());return incident;
 }
 @Transactional public IncidentView remote(UUID actor,UUID membership,UUID key) {
  circle.requireUser(actor);String source="remote:"+actor+":"+key;repo.lockSource(source);
  UUID recipient=circle.remoteRecipient(actor,membership);circle.lockRecipient(recipient);circle.remoteRecipient(actor,membership);
  if(repo.bySource(source).isEmpty())limits.check("remote-sos:"+actor,30);
  return view(actor,open(recipient,actor,"REMOTE",null,source).id());
 }
 private void alert(IncidentRepository.Incident incident,UUID user,String stage) {
  if(repo.addAlert(incident.id(),user,stage,clock.instant())) {
   repo.event(incident.id(),null,"ALERT_QUEUED",clock.instant(),"alert:"+incident.id()+":"+user);
   notifications.queue(user,incident.id(),"SOS_ALERT",repo.preferences(user).emailAlerts(),clock.instant(),"alert:"+incident.id()+":"+user);
  }
 }
 private boolean allowed(IncidentRepository.Incident i,UUID actor) {
  if(people.eligible(actor).isEmpty())return false;
  if(i.recipient().equals(actor) || circle.guardian(i.recipient(),actor))return true;
  var alert=repo.alertFor(i.id(),actor);
  if(i.state().equals("RESOLVED")||circle.excluded(i.recipient(),actor)||alert.isEmpty())return false;
  if(alert.get().stage().equals("GUARDIANS"))return false;
  return actor.equals(i.responder())?repo.preferences(actor).nearbyOptIn():eligible(i,actor,alert.get().stage());
 }
 public IncidentView view(UUID actor,UUID id) {
  var i=required(id);if(!allowed(i,actor))throw new ResponseStatusException(NOT_FOUND);
  boolean exact=i.recipient().equals(actor) || (!i.state().equals("RESOLVED") && (circle.guardian(i.recipient(),actor) || actor.equals(i.responder())));
  var point=exact?repo.point(i.recipient()).orElse(null):null;
  String state=!exact?"WITHHELD":point==null?"UNAVAILABLE":fresh(point)?"RECENT":"LAST_KNOWN";
  Map<String,String> summary=null;String snapshot=exact?repo.passport(id):null;if(snapshot!=null){summary=new LinkedHashMap<>();for(var e:json.readValue(snapshot,Map.class).entrySet()){var entry=(Map.Entry<?,?>)e;summary.put(entry.getKey().toString(),entry.getValue().toString());}}
  return new IncidentView(i.id(),i.recipient(),exact?people.eligible(i.recipient()).map(IdentityDirectory.Person::name).orElse("Unavailable account"):"Person needing help",exact?i.actor():null,i.trigger(),i.state(),i.openedAt(),i.responder(),i.stage(),i.deadline(),point,state,exact?i.address():null,exact?(summary==null?"UNAVAILABLE":"AVAILABLE"):"WITHHELD",summary,!i.state().equals("RESOLVED")&&(i.recipient().equals(actor)||actor.equals(i.responder())));
 }
 public List<IncidentView> list(UUID actor,int page) { page(page);return repo.list(actor,page).stream().filter(i->allowed(i,actor)).map(i->view(actor,i.id())).toList(); }
 public List<IncidentRepository.Event> timeline(UUID actor,UUID id,int page) { var projection=view(actor,id);page(page);return repo.timeline(id,page).stream().map(e->projection.locationStatus().equals("WITHHELD")?new IncidentRepository.Event(e.sequence(),e.kind(),null,e.occurredAt()):e).toList(); }
 public static void page(int page) { if(page<0||page>10000)throw new ResponseStatusException(BAD_REQUEST); }
 public boolean fresh(IncidentRepository.Point p) { return p!=null && !p.observedAt().isBefore(clock.instant().minusSeconds(300)); }
 @Transactional public void location(UUID actor,IncidentRepository.Point p) {
  circle.requireUser(actor);circle.lockRecipient(actor);limits.check("location:"+actor,180);
  if(!Double.isFinite(p.latitude()) || !Double.isFinite(p.longitude()) || !Double.isFinite(p.accuracy()) || Math.abs(p.latitude())>90 || Math.abs(p.longitude())>180 || p.accuracy()<0 || p.accuracy()>10000 || p.observedAt()==null || p.observedAt().isBefore(clock.instant().minusSeconds(300)) || p.observedAt().isAfter(clock.instant().plusSeconds(30)))throw new ResponseStatusException(BAD_REQUEST);
  if(!repo.savePoint(actor,p,clock.instant()))throw new ResponseStatusException(CONFLICT);
 }
 @Transactional public void incidentLocation(UUID actor,UUID id,IncidentRepository.Point p) { var i=required(id);if(!i.recipient().equals(actor)||i.state().equals("RESOLVED"))throw new ResponseStatusException(NOT_FOUND);location(actor,p); }
 @Transactional public void clearLocation(UUID actor) { circle.lockRecipient(actor);repo.clearPoint(actor); }
 @Transactional public void resolve(UUID actor,UUID id,String reason) {
  var before=required(id);circle.lockRecipient(before.recipient());var i=required(id);view(actor,id);
  if(!i.recipient().equals(actor)&&!actor.equals(i.responder()))throw new ResponseStatusException(FORBIDDEN);
  if(i.state().equals("RESOLVED"))return;
  repo.resolve(id,reason,clock.instant());repo.event(id,actor,"RESOLVED",clock.instant(),"resolved:"+id);
  notifyStatus(i,"INCIDENT_RESOLVED");
 }
 public static double distance(IncidentRepository.Point a,IncidentRepository.Point b) {
  double lat=Math.toRadians(b.latitude()-a.latitude()),lon=Math.toRadians(b.longitude()-a.longitude());
  double h=Math.pow(Math.sin(lat/2),2)+Math.cos(Math.toRadians(a.latitude()))*Math.cos(Math.toRadians(b.latitude()))*Math.pow(Math.sin(lon/2),2);
  return 6371000*2*Math.asin(Math.sqrt(Math.min(1,h)));
 }
 private boolean eligible(IncidentRepository.Incident i,UUID user,String stage) {
  if(user.equals(i.recipient())||people.eligible(user).isEmpty()||circle.excluded(i.recipient(),user))return false;
  if(stage.equals("GUARDIANS"))return circle.guardian(i.recipient(),user);
  if(!repo.preferences(user).nearbyOptIn())return false;
  var origin=repo.point(i.recipient()).orElse(null);var nearby=repo.point(user).orElse(null);
  return fresh(origin)&&fresh(nearby)&&distance(origin,nearby)<=(stage.equals("NEIGHBORS_500M")?500:1000)+0.000001;
 }
 @Transactional public void advance(UUID id) {
  var initial=required(id);circle.lockRecipient(initial.recipient());var i=required(id);
  if(!i.state().equals("OPEN")||i.deadline()==null||clock.instant().isBefore(i.deadline()))return;
  String next=switch(i.stage()){case "GUARDIANS"->"NEIGHBORS_500M";case "NEIGHBORS_500M"->"NEIGHBORS_1KM";default->"FALLBACK";};
  int queued=0;
  if(!next.equals("FALLBACK"))for(UUID neighbor:repo.optedIn())if(eligible(i,neighbor,next)&&repo.alertFor(id,neighbor).isEmpty()){alert(i,neighbor,next);queued++;}
  Instant deadline=next.equals("FALLBACK")?null:queued==0?clock.instant():i.deadline().plusSeconds(waitSeconds);
  repo.stage(id,next,deadline);repo.event(id,null,"STAGE_"+next,clock.instant(),"stage:"+id+":"+next);
  if(next.equals("FALLBACK"))notifyStatus(i,"FALLBACK_AVAILABLE");
 }
 public record AlertView(UUID id,UUID incidentId,String stage,String status,String incidentState,boolean canAccept) {}
 public List<AlertView> alerts(UUID actor,int page) { page(page);return repo.alerts(actor,page).stream().map(a->{var i=required(a.incidentId());return new AlertView(a.id(),i.id(),a.stage(),a.status(),i.state(),i.state().equals("OPEN")&&a.status().equals("PENDING")&&eligible(i,actor,a.stage()));}).toList(); }
 @Transactional public IncidentView accept(UUID actor,UUID alertId) {
  var alert=repo.alert(alertId).orElseThrow(()->new ResponseStatusException(NOT_FOUND));
  if(!alert.recipient().equals(actor))throw new ResponseStatusException(NOT_FOUND);
  var before=required(alert.incidentId());circle.lockRecipient(before.recipient());var i=required(before.id());alert=repo.alert(alertId).orElseThrow();
  if(actor.equals(i.responder())&&i.state().equals("CLAIMED"))return view(actor,i.id());
  repo.lockPreferences(actor);if(!eligible(i,actor,alert.stage()))throw new ResponseStatusException(NOT_FOUND);
  if(!alert.status().equals("PENDING")||!repo.assign(i.id(),actor))throw new ResponseStatusException(CONFLICT);
  repo.respond(alertId,"ACCEPTED",clock.instant());repo.event(i.id(),actor,"RESPONDER_ASSIGNED",clock.instant(),"assignment:"+i.id());notifyStatus(i,"INCIDENT_CLAIMED");return view(actor,i.id());
 }
 @Transactional public void decline(UUID actor,UUID alertId) {
  var alert=repo.alert(alertId).orElseThrow(()->new ResponseStatusException(NOT_FOUND));if(!alert.recipient().equals(actor))throw new ResponseStatusException(NOT_FOUND);
  circle.lockRecipient(required(alert.incidentId()).recipient());alert=repo.alert(alertId).orElseThrow();
  if(alert.status().equals("DECLINED"))return;if(!alert.status().equals("PENDING"))throw new ResponseStatusException(CONFLICT);
  repo.respond(alertId,"DECLINED",clock.instant());repo.event(alert.incidentId(),actor,"ALERT_DECLINED",clock.instant(),"decline:"+alertId);
 }
 private void notifyStatus(IncidentRepository.Incident i,String kind) {
  Set<UUID> recipients=new HashSet<>(repo.recipients(i.id()));recipients.add(i.recipient());
  for(UUID user:recipients)notifications.queue(user,i.id(),kind,repo.preferences(user).emailAlerts(),clock.instant(),kind+":"+i.id()+":"+user);
 }
 public IncidentRepository.Preferences preferences(UUID actor){return repo.preferences(actor);}
 @Transactional public void preferences(UUID actor,IncidentRepository.Preferences p){circle.requireUser(actor);repo.preferences(actor,p,clock.instant());}
 public record AmbulanceHandoff(String status,UUID incidentId,IncidentRepository.Point pickup,String pickupAddress,String emergencyNumber){}
 public AmbulanceHandoff ambulance(UUID actor,UUID id){var i=required(id);if(!i.recipient().equals(actor)&&!circle.guardian(i.recipient(),actor))throw new ResponseStatusException(NOT_FOUND);if(i.state().equals("RESOLVED"))throw new ResponseStatusException(CONFLICT);var safe=view(actor,id);return new AmbulanceHandoff("AMBULANCE_MODULE_UNAVAILABLE",id,safe.location(),safe.pickupAddress(),"999");}
}
