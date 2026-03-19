package org.skywatch.skywatchapi.notifications;

public interface NotificationSender {
    NotificationChannel channel();

    void send(String payload);
}
