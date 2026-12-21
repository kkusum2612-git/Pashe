package com.pashe.app.guardian.checkin;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(name="pashe.guardian.scheduling-enabled",havingValue="true",matchIfMissing=true)
public class CheckInWorker {
 private final CheckInRepository repo;private final CheckInService service;private final Clock clock;
 public CheckInWorker(CheckInRepository repo,CheckInService service,Clock clock){this.repo=repo;this.service=service;this.clock=clock;}
 @Scheduled(fixedDelay=10000) public void tick(){
  for(var s:repo.dueSchedules(clock.instant()))try{service.materialize(s.id());}catch(RuntimeException e){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Check-in scheduling will retry");}
  for(var o:repo.due(clock.instant()))try{service.miss(o.id());}catch(RuntimeException e){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Missed check-in processing will retry");}
 }
}
