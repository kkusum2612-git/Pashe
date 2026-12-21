package com.pashe.app.shared.notifications;
import java.util.UUID;
public interface NotificationAuthorization { boolean mayDeliver(UUID recipient,UUID incident); }
