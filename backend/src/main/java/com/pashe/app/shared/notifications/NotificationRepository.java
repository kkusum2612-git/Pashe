package com.pashe.app.shared.notifications;
import java.time.*;
import java.util.*;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
@Repository
public class NotificationRepository {
 private final JdbcTemplate db;public NotificationRepository(JdbcTemplate db){this.db=db;}
 public record Job(UUID id,UUID recipient,UUID incident,boolean email,int attempts){}
 public List<Job> exhausted(Instant now){return db.query("UPDATE notification_outbox SET status='FAILED',lease_until=NULL WHERE status='SENDING' AND attempts>=5 AND lease_until<=? RETURNING id,recipient_id,incident_id,email_requested,attempts",(r,n)->new Job(r.getObject("id",UUID.class),r.getObject("recipient_id",UUID.class),r.getObject("incident_id",UUID.class),r.getBoolean("email_requested"),r.getInt("attempts")),Timestamp.from(now));}
 public List<Job> claim(Instant now){return db.query("""
  UPDATE notification_outbox SET status='SENDING',attempts=attempts+1,lease_until=?
  WHERE id IN (SELECT id FROM notification_outbox WHERE attempts<5 AND next_attempt_at<=?
    AND (status='PENDING' OR (status='SENDING' AND lease_until<=?)) ORDER BY next_attempt_at,id FOR UPDATE SKIP LOCKED LIMIT 20)
  RETURNING id,recipient_id,incident_id,email_requested,attempts
  """,(r,n)->new Job(r.getObject("id",UUID.class),r.getObject("recipient_id",UUID.class),r.getObject("incident_id",UUID.class),r.getBoolean("email_requested"),r.getInt("attempts")),Timestamp.from(now.plusSeconds(60)),Timestamp.from(now),Timestamp.from(now));}
 public boolean finish(Job job,boolean success,boolean suppressed,Instant now){String state=success?"SENT":suppressed||job.attempts()>=5?"FAILED":"PENDING";return db.update("UPDATE notification_outbox SET status=?,lease_until=NULL,next_attempt_at=? WHERE id=? AND attempts=? AND status='SENDING'",state,Timestamp.from(now.plusSeconds(Math.min(3600,30L<<job.attempts()))),job.id(),job.attempts())==1;}
 public void queue(UUID recipient,UUID incident,String kind,boolean email,Instant now,String key) {
  db.update("INSERT INTO notification_outbox(id,recipient_id,incident_id,kind,created_at,email_requested,next_attempt_at,dedupe_key) VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(dedupe_key) DO NOTHING",UUID.randomUUID(),recipient,incident,kind,Timestamp.from(now),email,Timestamp.from(now),key);
 }
 public List<NotificationService.Notice> inbox(UUID user,int page) { return db.query("SELECT * FROM notification_outbox WHERE recipient_id=? ORDER BY created_at DESC,id LIMIT 50 OFFSET ?",(r,n)->new NotificationService.Notice(r.getObject("id",UUID.class),r.getObject("incident_id",UUID.class),r.getString("kind"),r.getTimestamp("created_at").toInstant(),r.getTimestamp("read_at")!=null,r.getString("status")),user,page*50); }
 public void read(UUID user,UUID id,Instant now) { db.update("UPDATE notification_outbox SET read_at=? WHERE recipient_id=? AND id=?",Timestamp.from(now),user,id); }
}
