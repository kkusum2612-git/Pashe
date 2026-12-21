package com.pashe.app.guardian.incident;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(name="pashe.guardian.scheduling-enabled",havingValue="true",matchIfMissing=true)
public class IncidentWorker {
 private final IncidentRepository repo;private final IncidentService service;private final Clock clock;
 public IncidentWorker(IncidentRepository repo,IncidentService service,Clock clock) { this.repo=repo;this.service=service;this.clock=clock; }
 @Scheduled(fixedDelay=1000) public void activate() { for(var r:repo.dueRequests(clock.instant())) { try { service.activate(r.id()); } catch(RuntimeException e) { org.slf4j.LoggerFactory.getLogger(getClass()).warn("SOS activation will retry; no private payload logged"); } } }
 @Scheduled(fixedDelay=1000) public void escalate() { for(var i:repo.dueEscalations(clock.instant()))try{service.advance(i.id());}catch(RuntimeException e){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Escalation will retry");} }
 @Scheduled(fixedDelay=3600000) public void purgeLocations(){repo.purgePoints(clock.instant().minusSeconds(86400));}
}
