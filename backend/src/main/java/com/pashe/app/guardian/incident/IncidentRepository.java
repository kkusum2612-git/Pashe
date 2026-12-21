package com.pashe.app.guardian.incident;

import java.time.*;
import java.sql.*;
import java.util.*;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;

@Repository
public class IncidentRepository {
 private final JdbcTemplate db;
 public IncidentRepository(JdbcTemplate db) { this.db=db; }
 public record Request(UUID id,UUID recipient,UUID actor,String status,Instant deadline,UUID incidentId,String address) {}
 public record Incident(UUID id,UUID recipient,UUID actor,String trigger,String state,Instant openedAt,UUID responder,String stage,Instant deadline,String address) {}
 public record Point(double latitude,double longitude,double accuracy,Instant observedAt) {}
 public record Alert(UUID id,UUID incidentId,UUID recipient,String stage,String status) {}
 public record Event(long sequence,String kind,UUID actor,Instant occurredAt) {}
 private static Instant instant(ResultSet r,String key) throws SQLException { return r.getTimestamp(key)==null?null:r.getTimestamp(key).toInstant(); }
 private static Timestamp ts(Instant i) { return i==null?null:Timestamp.from(i); }
 private final RowMapper<Request> requests=(r,n)->new Request(r.getObject("id",UUID.class),r.getObject("care_recipient_id",UUID.class),r.getObject("initiated_by",UUID.class),r.getString("status"),instant(r,"activation_deadline"),r.getObject("activated_incident_id",UUID.class),r.getString("pickup_address"));
 private final RowMapper<Incident> incidents=(r,n)->new Incident(r.getObject("id",UUID.class),r.getObject("care_recipient_id",UUID.class),r.getObject("triggered_by_user_id",UUID.class),r.getString("trigger_type"),r.getString("state"),instant(r,"opened_at"),r.getObject("assigned_responder_id",UUID.class),r.getString("stage"),instant(r,"escalation_deadline"),r.getString("pickup_address"));
 private final RowMapper<Alert> alerts=(r,n)->new Alert(r.getObject("id",UUID.class),r.getObject("incident_id",UUID.class),r.getObject("recipient_id",UUID.class),r.getString("stage"),r.getString("status"));
 public Optional<Request> request(UUID id) { return db.query("SELECT * FROM sos_requests WHERE id=?",requests,id).stream().findFirst(); }
 public Optional<Request> existingRequest(UUID user,UUID key) { return db.query("SELECT * FROM sos_requests WHERE care_recipient_id=? AND (idempotency_key=? OR status='COUNTDOWN') ORDER BY (idempotency_key=?) DESC,created_at DESC LIMIT 1",requests,user,key,key).stream().findFirst(); }
 public List<Request> currentRequests(UUID user) { return db.query("SELECT * FROM sos_requests WHERE care_recipient_id=? ORDER BY created_at DESC LIMIT 1",requests,user); }
 public Request createRequest(UUID user,UUID key,String address,Instant now) {
  UUID id=UUID.randomUUID();db.update("INSERT INTO sos_requests(id,care_recipient_id,initiated_by,status,created_at,activation_deadline,idempotency_key,pickup_address) VALUES (?,?,?,'COUNTDOWN',?,?,?,?)",id,user,user,ts(now),ts(now.plusSeconds(10)),key,address);
  requestEvent(id,"COUNTDOWN_STARTED",now);return request(id).orElseThrow();
 }
 public void cancel(UUID id,Instant now) { db.update("UPDATE sos_requests SET status='CANCELED',canceled_at=? WHERE id=?",ts(now),id);requestEvent(id,"CANCELED",now); }
 public void activate(UUID id,UUID incident,Instant now) { db.update("UPDATE sos_requests SET status='ACTIVATED',activated_incident_id=? WHERE id=?",incident,id);requestEvent(id,"ACTIVATED",now); }
 private void requestEvent(UUID id,String kind,Instant now) { db.update("INSERT INTO sos_request_events VALUES (?,?,?,?)",UUID.randomUUID(),id,kind,ts(now)); }
 public List<Request> dueRequests(Instant now) { return db.query("SELECT * FROM sos_requests WHERE status='COUNTDOWN' AND activation_deadline<=? ORDER BY activation_deadline LIMIT 100",requests,ts(now)); }
 public Optional<Incident> incident(UUID id) { return db.query("SELECT * FROM sos_incidents WHERE id=?",incidents,id).stream().findFirst(); }
 public void passport(UUID id,String json){db.update("UPDATE sos_incidents SET passport_summary=CAST(? AS JSONB) WHERE id=?",json,id);}
 public String passport(UUID id){return db.queryForObject("SELECT passport_summary::text FROM sos_incidents WHERE id=?",String.class,id);}
 public void lockPreferences(UUID user){db.queryForList("SELECT user_id FROM guardian_preferences WHERE user_id=? FOR UPDATE",user);}
 public void lockSource(String key) { db.query("SELECT pg_advisory_xact_lock(hashtextextended(?,1))",r -> {},key); }
 public Optional<Incident> bySource(String key) { return db.query("SELECT i.* FROM sos_incidents i JOIN sos_timeline t ON t.incident_id=i.id WHERE t.event_key=?",incidents,key).stream().findFirst(); }
 public Optional<Incident> active(UUID user) { return db.query("SELECT * FROM sos_incidents WHERE care_recipient_id=? AND state<>'RESOLVED'",incidents,user).stream().findFirst(); }
 public List<Incident> list(UUID actor,int page) { return db.query("SELECT * FROM sos_incidents WHERE care_recipient_id=? OR id IN (SELECT incident_id FROM sos_alerts WHERE recipient_id=?) ORDER BY opened_at DESC,id LIMIT 50 OFFSET ?",incidents,actor,actor,page*50); }
 public Incident open(UUID user,UUID actor,String trigger,String address,Instant now,long waitSeconds) {
  UUID id=UUID.randomUUID();db.update("INSERT INTO sos_incidents(id,care_recipient_id,triggered_by_user_id,trigger_type,state,opened_at,pickup_address,escalation_deadline) VALUES (?,?,?,?,'OPEN',?,?,?)",id,user,actor,trigger,ts(now),address,ts(now.plusSeconds(waitSeconds))); event(id,actor,"OPENED_"+trigger,now,"opened:"+id);return incident(id).orElseThrow();
 }
 public void event(UUID id,UUID actor,String kind,Instant now,String key) { db.update("INSERT INTO sos_timeline(incident_id,actor_id,kind,occurred_at,event_key) VALUES (?,?,?,?,?) ON CONFLICT(event_key) DO NOTHING",id,actor,kind,ts(now),key); }
 public List<Event> timeline(UUID id,int page) { return db.query("SELECT * FROM sos_timeline WHERE incident_id=? ORDER BY sequence LIMIT 50 OFFSET ?",(r,n)->new Event(r.getLong("sequence"),r.getString("kind"),r.getObject("actor_id",UUID.class),instant(r,"occurred_at")),id,page*50); }
 public Optional<Point> point(UUID user) { return db.query("SELECT * FROM guardian_locations WHERE user_id=?",(r,n)->new Point(r.getDouble("latitude"),r.getDouble("longitude"),r.getDouble("accuracy"),instant(r,"observed_at")),user).stream().findFirst(); }
 public boolean savePoint(UUID user,Point point,Instant now) { return db.update("INSERT INTO guardian_locations VALUES (?,?,?,?,?,?) ON CONFLICT(user_id) DO UPDATE SET latitude=excluded.latitude,longitude=excluded.longitude,accuracy=excluded.accuracy,observed_at=excluded.observed_at,received_at=excluded.received_at WHERE guardian_locations.observed_at<excluded.observed_at",user,point.latitude(),point.longitude(),point.accuracy(),ts(point.observedAt()),ts(now))==1; }
 public void clearPoint(UUID user) { db.update("DELETE FROM guardian_locations WHERE user_id=?",user); }
 public void purgePoints(Instant cutoff) { db.update("DELETE FROM guardian_locations WHERE observed_at<?",ts(cutoff)); }
 public List<UUID> optedIn() { return db.queryForList("SELECT user_id FROM guardian_preferences WHERE nearby_opt_in=TRUE",UUID.class); }
 public record Preferences(boolean nearbyOptIn,boolean emailAlerts) {}
 public Preferences preferences(UUID user) { return db.query("SELECT * FROM guardian_preferences WHERE user_id=?",(r,n)->new Preferences(r.getBoolean("nearby_opt_in"),r.getBoolean("email_alerts")),user).stream().findFirst().orElse(new Preferences(false,false)); }
 public void preferences(UUID user,Preferences p,Instant now) { db.update("INSERT INTO guardian_preferences VALUES (?,?,?,?) ON CONFLICT(user_id) DO UPDATE SET nearby_opt_in=excluded.nearby_opt_in,email_alerts=excluded.email_alerts,updated_at=excluded.updated_at",user,p.nearbyOptIn(),p.emailAlerts(),ts(now)); }
 public Optional<Alert> alert(UUID id) { return db.query("SELECT * FROM sos_alerts WHERE id=?",alerts,id).stream().findFirst(); }
 public Optional<Alert> alertFor(UUID incident,UUID user) { return db.query("SELECT * FROM sos_alerts WHERE incident_id=? AND recipient_id=?",alerts,incident,user).stream().findFirst(); }
 public List<Alert> alerts(UUID user,int page) { return db.query("SELECT * FROM sos_alerts WHERE recipient_id=? ORDER BY created_at DESC,id LIMIT 50 OFFSET ?",alerts,user,page*50); }
 public boolean addAlert(UUID incident,UUID user,String stage,Instant now) { return db.update("INSERT INTO sos_alerts(id,incident_id,recipient_id,stage,created_at) VALUES (?,?,?,?,?) ON CONFLICT(incident_id,recipient_id) DO NOTHING",UUID.randomUUID(),incident,user,stage,ts(now))==1; }
 public void resolve(UUID id,String reason,Instant now) { db.update("UPDATE sos_incidents SET state='RESOLVED',resolved_at=?,resolution_reason=?,escalation_deadline=NULL WHERE id=?",ts(now),reason,id); }
 public List<Incident> dueEscalations(Instant now) { return db.query("SELECT * FROM sos_incidents WHERE state='OPEN' AND escalation_deadline<=? ORDER BY escalation_deadline LIMIT 100",incidents,ts(now)); }
 public void stage(UUID id,String stage,Instant deadline) { db.update("UPDATE sos_incidents SET stage=?,escalation_deadline=? WHERE id=?",stage,ts(deadline),id); }
 public boolean assign(UUID id,UUID responder) { return db.update("UPDATE sos_incidents SET state='CLAIMED',assigned_responder_id=?,escalation_deadline=NULL WHERE id=? AND state='OPEN' AND assigned_responder_id IS NULL",responder,id)==1; }
 public void respond(UUID alert,String status,Instant now) { db.update("UPDATE sos_alerts SET status=?,responded_at=? WHERE id=?",status,ts(now),alert); }
 public List<UUID> recipients(UUID incident) { return db.queryForList("SELECT recipient_id FROM sos_alerts WHERE incident_id=?",UUID.class,incident); }
}
