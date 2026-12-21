package com.pashe.app.shared.notifications;
import java.util.UUID;
public record NotificationDeliveryEvent(UUID notificationId,UUID incidentId,int attempt,String status) {}
