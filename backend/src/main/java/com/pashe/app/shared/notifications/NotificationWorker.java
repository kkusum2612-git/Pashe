package com.pashe.app.shared.notifications;
import java.time.Clock;
import com.pashe.app.identity.IdentityDirectory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(name="pashe.guardian.scheduling-enabled",havingValue="true",matchIfMissing=true)
public class NotificationWorker {
 private final NotificationRepository repo;private final NotificationAuthorization authorization;private final IdentityDirectory people;private final JavaMailSender mail;private final ApplicationEventPublisher events;private final Clock clock;private final String frontend,from;
 public NotificationWorker(NotificationRepository repo,NotificationAuthorization authorization,IdentityDirectory people,JavaMailSender mail,ApplicationEventPublisher events,Clock clock,@Value("${pashe.auth.frontend-url}") String frontend,@Value("${pashe.auth.mail-from}") String from){this.repo=repo;this.authorization=authorization;this.people=people;this.mail=mail;this.events=events;this.clock=clock;this.frontend=frontend;this.from=from;}
 @Scheduled(fixedDelay=2000) public void tick(){for(var job:repo.exhausted(clock.instant()))events.publishEvent(new NotificationDeliveryEvent(job.id(),job.incident(),job.attempts(),"FAILED"));for(var job:repo.claim(clock.instant()))deliver(job);}
 public void deliver(NotificationRepository.Job job){boolean success=false,suppressed=false;
  try{var person=people.eligible(job.recipient());if(person.isEmpty()||!authorization.mayDeliver(job.recipient(),job.incident()))suppressed=true;
   else{if(job.email()){var message=new SimpleMailMessage();message.setTo(person.get().email());message.setFrom(from);message.setSubject("Pashe care update / পাশে সহায়তা আপডেট");message.setText("Open Pashe to review an update. / আপডেট দেখতে পাশে খুলুন।\n"+frontend+"/#/guardian/incidents/"+job.incident()+"\nCourse prototype; no ambulance has been dispatched.");mail.send(message);}success=true;}
  }catch(RuntimeException ex){/* Persist retry; never log coordinates, addresses, message bodies or exceptions with recipient data. */}
  if(repo.finish(job,success,suppressed,clock.instant()))events.publishEvent(new NotificationDeliveryEvent(job.id(),job.incident(),job.attempts(),suppressed?"SUPPRESSED":success?"SENT":"FAILED"));
 }
}
