package org.skywatch.skywatchapi.alerts;

public interface Notifier {
    void notify(AlertNotification n);

    record AlertNotification(
            java.util.UUID ruleId,
            java.util.UUID routeId,
            java.math.BigDecimal price,
            String currency,
            java.time.Instant observedAt
    ) {}
}
