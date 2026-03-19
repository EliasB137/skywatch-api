package org.skywatch.skywatchapi.alerts;

import org.skywatch.skywatchapi.notifications.AlertNotificationPayload;
import org.skywatch.skywatchapi.notifications.OutboxWriter;
import org.skywatch.skywatchapi.pricing.PriceSnapshot;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.Route;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

@Service
public class AlertEngine {

    private static final String AVIASALES_BASE_URL = "https://www.aviasales.com";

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
    public void evaluate(Route route, PriceSnapshot snapshot, PriceProvider.PriceOffer matchedOffer) {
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

                AlertNotificationPayload payload = new AlertNotificationPayload(
                        event.getId(),
                        rule.getId(),
                        rule.getRouteId(),
                        route.getOrigin(),
                        route.getDestination(),
                        route.getCabinClass(),
                        route.getTripType(),
                        rule.getTargetPrice(),
                        snapshot.getPriceAmount(),
                        snapshot.getCurrency(),
                        snapshot.getObservedAt(),
                        matchedOffer.departureAt(),
                        offsetId(matchedOffer.departureAt()),
                        matchedOffer.returnAt(),
                        offsetId(matchedOffer.returnAt()),
                        stayDays(matchedOffer.departureAt(), matchedOffer.returnAt()),
                        matchedOffer.transfers(),
                        matchedOffer.returnTransfers(),
                        matchedOffer.outboundDurationMinutes(),
                        matchedOffer.returnDurationMinutes(),
                        matchedOffer.airline(),
                        bookingUrl(matchedOffer.deepLink())
                );

                String payloadJson = objectMapper.writeValueAsString(payload);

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

    private Integer stayDays(OffsetDateTime departureAt, OffsetDateTime returnAt) {
        if (departureAt == null || returnAt == null) {
            return null;
        }
        return Math.toIntExact(java.time.temporal.ChronoUnit.DAYS.between(
                departureAt.toLocalDate(),
                returnAt.toLocalDate()
        ) + 1);
    }

    private String offsetId(OffsetDateTime value) {
        return value == null ? null : value.getOffset().getId();
    }

    private String bookingUrl(String deepLink) {
        if (deepLink == null || deepLink.isBlank()) {
            return null;
        }
        if (deepLink.startsWith("http://") || deepLink.startsWith("https://")) {
            return deepLink;
        }
        if (deepLink.startsWith("/")) {
            return AVIASALES_BASE_URL + deepLink;
        }
        return AVIASALES_BASE_URL + "/" + deepLink;
    }
}
