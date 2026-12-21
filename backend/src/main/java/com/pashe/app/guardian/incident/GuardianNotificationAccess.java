package com.pashe.app.guardian.incident;
import java.time.Clock;
import java.util.UUID;
import com.pashe.app.shared.notifications.*;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
@Component
public class GuardianNotificationAccess implements NotificationAuthorization {
 private final IncidentService service;private final IncidentRepository repo;private final Clock clock;
 public GuardianNotificationAccess(IncidentService service,IncidentRepository repo,Clock clock){this.service=service;this.repo=repo;this.clock=clock;}
 public boolean mayDeliver(UUID recipient,UUID incident){try{service.view(recipient,incident);return true;}catch(ResponseStatusException ex){return false;}}
 @EventListener public void delivery(NotificationDeliveryEvent event){repo.event(event.incidentId(),null,"ALERT_DELIVERY_"+event.status(),clock.instant(),"delivery:"+event.notificationId()+":"+event.attempt()+":"+event.status());}
}
