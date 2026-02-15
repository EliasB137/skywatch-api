package org.skywatch.skywatchapi.alerts;

import com.fasterxml.jackson.core.JsonProcessingException;
import org.skywatch.skywatchapi.notifications.OutboxWriter;
import org.skywatch.skywatchapi.pricing.PriceSnapshot;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Service
public class AlertEngine {

    private final AlertRuleRepository rules;
    private final AlertEventRepository events;
    private final OutboxWriter outboxWriter;
    private final ObjectMapper objectMapper; // Spring provides this automatically

    public AlertEngine(AlertRuleRepository rules, AlertEventRepository events,
                       OutboxWriter outboxWriter, ObjectMapper objectMapper) {
        this.rules = rules;
        this.events = events;
        this.outboxWriter = outboxWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void evaluate(PriceSnapshot snapshot) {
        // 1. Fetch only relevant, active rules for this specific flight
        var applicable = rules.findByRouteIdAndActiveTrue(snapshot.getRouteId());

        for (var rule : applicable) {
            // 2. Safety check: Ensure the currencies match
            if (!rule.getCurrency().equalsIgnoreCase(snapshot.getCurrency())) continue;

            // 3. The "Hit" logic: Is the price low enough?
            boolean priceDropped = snapshot.getPriceAmount().compareTo(rule.getTargetPrice()) <= 0;
            if (!priceDropped) continue;

            // 4. Anti-Spam: Check if we are in the cooldown period
            if (isInCooldown(rule.getLastTriggeredAt(), rule.getCooldownMinutes())) continue;

            // 5. Idempotency & Persistence: Save the event and the outbox message
            try {
                // Save the history record (the 'Event')
                var event = events.save(AlertEvent.of(rule.getId(), snapshot.getId()));

                // Prepare the "Sticky Note" (the 'Outbox Payload')
                var payloadMap = Map.of(
                        "ruleId", rule.getId().toString(),
                        "routeId", rule.getRouteId().toString(),
                        "price", snapshot.getPriceAmount().toPlainString(),
                        "currency", snapshot.getCurrency(),
                        "observedAt", snapshot.getObservedAt().toString()
                );

                String payloadJson = objectMapper.writeValueAsString(payloadMap);

                // Queue the notification for the background worker
                outboxWriter.enqueue(event.getId(), payloadJson);

                // 6. Update the rule's timestamp to start the cooldown timer
                rule.setLastTriggeredAt(Instant.now());
                rules.save(rule);

            } catch (Exception e) {
                // If anything goes wrong here, @Transactional will roll back the database
                // so we don't end up with partial data.
                throw new RuntimeException("Failed to process alert for rule: " + rule.getId(), e);
            }
        }
    }

    private boolean isInCooldown(Instant last, int cooldownMinutes) {
        if (last == null) return false;
        return last.plus(Duration.ofMinutes(cooldownMinutes)).isAfter(Instant.now());
    }
}
