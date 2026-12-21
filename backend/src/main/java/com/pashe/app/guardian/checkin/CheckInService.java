package com.pashe.app.guardian.checkin;
import java.time.*;
import java.util.*;
import com.pashe.app.guardian.carecircle.CareCircleService;
import com.pashe.app.guardian.incident.IncidentService;
import com.pashe.app.identity.IdentityDirectory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
@Service
public class CheckInService {
 private final CheckInRepository repo;private final CareCircleService circle;private final IncidentService incidents;private final IdentityDirectory people;private final Clock clock;
 public CheckInService(CheckInRepository repo,CareCircleService circle,IncidentService incidents,IdentityDirectory people,Clock clock){this.repo=repo;this.circle=circle;this.incidents=incidents;this.people=people;this.clock=clock;}
 public record Settings(boolean enabled,String localTime,String timezone,int graceMinutes){}
 public Settings settings(UUID user){return repo.current(user).map(s->new Settings(s.enabled(),s.localTime().toString(),s.timezone(),s.graceMinutes())).orElse(new Settings(false,"09:00","Asia/Dhaka",15));}
 @Transactional public Settings save(UUID user,Settings settings){
  circle.requireUser(user);circle.lockRecipient(user);
  LocalTime time;ZoneId zone;try{time=LocalTime.parse(settings.localTime());zone=ZoneId.of(settings.timezone());}catch(DateTimeException|NullPointerException e){throw new ResponseStatusException(BAD_REQUEST);}
  if(!ZoneId.getAvailableZoneIds().contains(zone.getId())||time.getSecond()!=0||time.getNano()!=0||settings.graceMinutes()<1||settings.graceMinutes()>120)throw new ResponseStatusException(BAD_REQUEST);
  repo.disable(user,clock.instant());LocalDate next=LocalDate.ofInstant(clock.instant(),zone);
  if(!next.atTime(time).atZone(zone).toInstant().isAfter(clock.instant()))next=next.plusDays(1);
  var schedule=repo.create(user,settings.enabled(),time,zone.getId(),settings.graceMinutes(),next,clock.instant());
  if(settings.enabled()){repo.createOccurrence(schedule,next);repo.next(schedule.id(),next.plusDays(1));}return settings(user);
 }
 @Transactional public void materialize(UUID id){
  var initial=repo.schedule(id).orElseThrow();circle.lockRecipient(initial.userId());var s=repo.schedule(id).orElseThrow();if(!s.enabled())return;
  LocalDate today=LocalDate.ofInstant(clock.instant(),ZoneId.of(s.timezone())),date=s.nextDate();
  for(int count=0;count<31&&!date.isAfter(today);count++,date=date.plusDays(1)){repo.createOccurrence(s,date);repo.next(id,date.plusDays(1));}
 }
 @Transactional public void complete(UUID actor,UUID id){
  circle.lockRecipient(actor);var o=repo.occurrence(id).orElseThrow(()->new ResponseStatusException(NOT_FOUND));
  if(!o.userId().equals(actor))throw new ResponseStatusException(NOT_FOUND);
  if(o.state().equals("CHECKED_IN"))return;
  if(!o.state().equals("PENDING")||!repo.schedule(o.scheduleId()).orElseThrow().enabled()||clock.instant().isBefore(o.opensAt())||!clock.instant().isBefore(o.deadlineAt()))throw new ResponseStatusException(CONFLICT);
  repo.complete(id,clock.instant());
 }
 @Transactional public void miss(UUID id){
  var initial=repo.occurrence(id).orElseThrow();circle.lockRecipient(initial.userId());var o=repo.occurrence(id).orElseThrow();
  if(!o.state().equals("PENDING")||clock.instant().isBefore(o.deadlineAt()))return;
  if(!repo.schedule(o.scheduleId()).orElseThrow().enabled()||people.eligible(o.userId()).isEmpty()){repo.cancel(id);return;}
  var incident=incidents.open(o.userId(),null,"MISSED_CHECK_IN",null,"checkin:"+o.id());repo.missed(id,incident.id());
 }
 public List<CheckInRepository.Occurrence> today(UUID user){return repo.today(user,clock.instant());}
 public List<CheckInRepository.Occurrence> history(UUID user,int page){IncidentService.page(page);return repo.history(user,page);}
}
