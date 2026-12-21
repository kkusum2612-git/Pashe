package com.pashe.app.guardian;
import java.time.*;
import java.util.*;
import com.pashe.app.shared.notifications.*;
import com.pashe.app.identity.IdentityDirectory;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.mockito.Mockito.*;
class NotificationTests {
 @Test void smtpFailurePersistsRetryWithoutTouchingIncident(){
  var repo=mock(NotificationRepository.class);var access=mock(NotificationAuthorization.class);var people=mock(IdentityDirectory.class);var mail=mock(JavaMailSender.class);var events=mock(ApplicationEventPublisher.class);Instant now=Instant.parse("2026-11-18T05:00:00Z");
  var job=new NotificationRepository.Job(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),true,1);
  when(people.eligible(job.recipient())).thenReturn(Optional.of(new IdentityDirectory.Person(job.recipient(),"Synthetic","synthetic@example.test")));when(access.mayDeliver(job.recipient(),job.incident())).thenReturn(true);doThrow(new MailSendException("unavailable")).when(mail).send(any(SimpleMailMessage.class));when(repo.finish(job,false,false,now)).thenReturn(true);
  new NotificationWorker(repo,access,people,mail,events,Clock.fixed(now,ZoneOffset.UTC),"http://localhost:5173","noreply@example.test").deliver(job);
  verify(repo).finish(job,false,false,now);verify(events).publishEvent(any(NotificationDeliveryEvent.class));
 }
}
