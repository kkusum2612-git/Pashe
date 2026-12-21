package com.pashe.app.shared.notifications;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

/** Durable in-app notification and outbox boundary. Payload deliberately contains no location or medical data. */
@Service
public class NotificationService {
 private final NotificationRepository repo;
 public NotificationService(NotificationRepository repo) { this.repo=repo; }
 public void queue(UUID recipient,UUID incident,String kind,boolean email,Instant now,String key) { repo.queue(recipient,incident,kind,email,now,key); }
 public record Notice(UUID id,UUID incidentId,String kind,Instant createdAt,boolean read,String deliveryStatus) {}
 public List<Notice> inbox(UUID user,int page) { return repo.inbox(user,page); }
 public void read(UUID user,UUID id,Instant now) { repo.read(user,id,now); }
}
