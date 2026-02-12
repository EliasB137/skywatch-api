package org.skywatch.skywatchapi.alerts;

import org.skywatch.skywatchapi.pricing.PriceSnapshot;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Service
public class AlertEngine {

    private final AlertRuleRepository rules;
    private final AlertEventRepository events;
    private final Notifier notifier;

    public AlertEngine(AlertRuleRepository rules, AlertEventRepository events, Notifier notifier) {
        this.rules = rules;
        this.events = events;
        this.notifier = notifier;
    }

    @Transactional
    public void evaluate(PriceSnapshot snapshot) {
        //
        var applicable = rules.findByRouteIdAndActiveTrue(snapshot.getRouteId());

        for (var rule : applicable) {
            // checks we are comparing same currencies
            if (!rule.getCurrency().equalsIgnoreCase(snapshot.getCurrency())) continue;

            boolean hit = snapshot.getPriceAmount().compareTo(rule.getTargetPrice()) <= 0;
            if (!hit) continue;

            if (isInCooldown(rule.getLastTriggeredAt(), rule.getCooldownMinutes())) continue;

            // idempotency: event unique on (rule, snapshot)
            try {
                events.save(AlertEvent.of(rule.getId(), snapshot.getId()));
            } catch (DataIntegrityViolationException dup) {
                continue; // already processed
            }

            notifier.notify(new Notifier.AlertNotification(
                    rule.getId(),
                    rule.getRouteId(),
                    snapshot.getPriceAmount(),
                    snapshot.getCurrency(),
                    snapshot.getObservedAt()
            ));

            rule.setLastTriggeredAt(Instant.now());
            rules.save(rule);
        }
    }

    private boolean isInCooldown(Instant last, int cooldownMinutes) {
        if (last == null) return false;
        return last.plus(Duration.ofMinutes(cooldownMinutes)).isAfter(Instant.now());
    }
}
