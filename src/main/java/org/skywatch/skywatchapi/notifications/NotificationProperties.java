package org.skywatch.skywatchapi.notifications;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "skywatch.notifications")
public record NotificationProperties(
        String webhookUrl,
        int batchSize,
        int maxAttempts,
        int baseBackoffSeconds,
        ResendProperties resend
) {
    public boolean webhookEnabled() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }

    public boolean emailEnabled() {
        return resend != null
                && resend.enabled()
                && hasText(resend.apiKey())
                && hasText(resend.fromEmail())
                && hasText(resend.toEmail());
    }

    public String resendBaseUrl() {
        return resend != null && hasText(resend.baseUrl())
                ? resend.baseUrl()
                : "https://api.resend.com";
    }

    public List<NotificationChannel> enabledChannels() {
        ArrayList<NotificationChannel> channels = new ArrayList<>();
        if (webhookEnabled()) {
            channels.add(NotificationChannel.WEBHOOK);
        }
        if (emailEnabled()) {
            channels.add(NotificationChannel.EMAIL);
        }
        return List.copyOf(channels);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public record ResendProperties(
            boolean enabled,
            String apiKey,
            String baseUrl,
            String fromEmail,
            String fromName,
            String toEmail
    ) {
        public String formattedFrom() {
            if (fromName == null || fromName.isBlank()) {
                return fromEmail;
            }
            return fromName + " <" + fromEmail + ">";
        }
    }
}
