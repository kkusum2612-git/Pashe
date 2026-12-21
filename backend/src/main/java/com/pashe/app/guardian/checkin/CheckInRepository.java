package com.pashe.app.guardian.checkin;
import java.time.*;
import java.util.*;
import java.sql.Timestamp;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;
@Repository
public class CheckInRepository {
 private final JdbcTemplate db;
 public CheckInRepository(JdbcTemplate db){this.db=db;}
 public record Schedule(UUID id,UUID userId,boolean enabled,LocalTime localTime,String timezone,int graceMinutes,LocalDate nextDate){}
 public record Occurrence(UUID id,UUID scheduleId,UUID userId,LocalDate localDate,Instant opensAt,Instant dueAt,Instant deadlineAt,String state,UUID incidentId,String timezone){}
 private final RowMapper<Schedule> schedules=(r,n)->new Schedule(r.getObject("id",UUID.class),r.getObject("user_id",UUID.class),r.getBoolean("enabled"),r.getObject("local_time",LocalTime.class),r.getString("timezone"),r.getInt("grace_minutes"),r.getObject("next_date",LocalDate.class));
 private final RowMapper<Occurrence> occurrences=(r,n)->new Occurrence(r.getObject("id",UUID.class),r.getObject("schedule_id",UUID.class),r.getObject("user_id",UUID.class),r.getObject("local_date",LocalDate.class),r.getTimestamp("opens_at").toInstant(),r.getTimestamp("due_at").toInstant(),r.getTimestamp("deadline_at").toInstant(),r.getString("state"),r.getObject("incident_id",UUID.class),r.getString("timezone"));
 public Optional<Schedule> current(UUID user){return db.query("SELECT * FROM check_in_schedules WHERE user_id=? ORDER BY revision DESC LIMIT 1",schedules,user).stream().findFirst();}
 public Optional<Schedule> schedule(UUID id){return db.query("SELECT * FROM check_in_schedules WHERE id=?",schedules,id).stream().findFirst();}
 public void disable(UUID user,Instant now){db.update("UPDATE check_in_schedules SET enabled=FALSE,updated_at=? WHERE user_id=? AND enabled",Timestamp.from(now),user);db.update("UPDATE check_in_occurrences SET state='CANCELED' WHERE user_id=? AND state='PENDING'",user);}
 public Schedule create(UUID user,boolean enabled,LocalTime time,String zone,int grace,LocalDate date,Instant now){UUID id=UUID.randomUUID();db.update("INSERT INTO check_in_schedules(id,user_id,enabled,local_time,timezone,grace_minutes,next_date,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?)",id,user,enabled,time,zone,grace,date,Timestamp.from(now),Timestamp.from(now));return schedule(id).orElseThrow();}
 public void next(UUID id,LocalDate date){db.update("UPDATE check_in_schedules SET next_date=? WHERE id=?",date,id);}
 public void createOccurrence(Schedule s,LocalDate date){ZoneId zone=ZoneId.of(s.timezone());Instant due=date.atTime(s.localTime()).atZone(zone).toInstant();db.update("INSERT INTO check_in_occurrences(id,schedule_id,user_id,local_date,opens_at,due_at,deadline_at,state) VALUES (?,?,?,?,?,?,?,'PENDING') ON CONFLICT(schedule_id,local_date) DO NOTHING",UUID.randomUUID(),s.id(),s.userId(),date,Timestamp.from(date.atStartOfDay(zone).toInstant()),Timestamp.from(due),Timestamp.from(due.plusSeconds(s.graceMinutes()*60L)));}
 public List<Schedule> dueSchedules(Instant now){return db.query("SELECT * FROM check_in_schedules WHERE enabled AND (next_date::timestamp AT TIME ZONE timezone)<=? ORDER BY next_date,id LIMIT 100",schedules,Timestamp.from(now));}
 private static final String SELECT="SELECT o.*,s.timezone FROM check_in_occurrences o JOIN check_in_schedules s ON s.id=o.schedule_id ";
 public Optional<Occurrence> occurrence(UUID id){return db.query(SELECT+"WHERE o.id=?",occurrences,id).stream().findFirst();}
 public List<Occurrence> due(Instant now){return db.query(SELECT+"WHERE o.state='PENDING' AND o.deadline_at<=? ORDER BY o.deadline_at,o.id LIMIT 100",occurrences,Timestamp.from(now));}
 public List<Occurrence> history(UUID user,int page){return db.query(SELECT+"WHERE o.user_id=? ORDER BY o.due_at DESC,o.id LIMIT 50 OFFSET ?",occurrences,user,page*50);}
 public List<Occurrence> today(UUID user,Instant now){return db.query(SELECT+"WHERE o.user_id=? AND o.local_date=(CAST(? AS TIMESTAMPTZ) AT TIME ZONE s.timezone)::date ORDER BY o.due_at DESC,o.id",occurrences,user,Timestamp.from(now));}
 public void complete(UUID id,Instant now){db.update("UPDATE check_in_occurrences SET state='CHECKED_IN',completed_at=? WHERE id=?",Timestamp.from(now),id);}
 public void missed(UUID id,UUID incident){db.update("UPDATE check_in_occurrences SET state='MISSED',incident_id=? WHERE id=?",incident,id);}
 public void cancel(UUID id){db.update("UPDATE check_in_occurrences SET state='CANCELED' WHERE id=?",id);}
}
