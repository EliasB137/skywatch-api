package org.skywatch.skywatchapi.alerts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.security.auth.message.MessagePolicy;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="alert_rules")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AlertRule {

    @Id
    private UUID id;

    @Column(name = "route_id", nullable = false)
    private UUID routeId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "target_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal targetPrice;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "cooldown_minutes", nullable = false)
    private int cooldownMinutes = 60;

    @Column(name = "last_triggered_at")
    private Instant lastTriggeredAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;


    public static AlertRule create(UUID routeId, BigDecimal targetPrice, String currency, int cooldownMinutes) {
        AlertRule r = new AlertRule();
        r.id = UUID.randomUUID();
        r.routeId = routeId;
        r.targetPrice = targetPrice;
        r.currency = currency;
        r.cooldownMinutes = cooldownMinutes;
        r.createdAt = Instant.now();
        r.active = true;
        return r;
    }
}
