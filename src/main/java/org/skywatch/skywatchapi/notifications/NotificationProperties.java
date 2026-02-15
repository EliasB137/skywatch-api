package org.skywatch.skywatchapi.notifications;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "skywatch.notifications")
public record NotificationProperties(
        String webhookUrl,
        int batchSize,
        int maxAttempts,
        int baseBackoffSeconds
) {}
