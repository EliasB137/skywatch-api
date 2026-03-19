package org.skywatch.skywatchapi.notifications;

import org.skywatch.skywatchapi.routes.RouteTripType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AlertNotificationPayload(
        Long alertEventId,
        UUID ruleId,
        UUID routeId,
        String origin,
        String destination,
        String cabinClass,
        RouteTripType tripType,
        BigDecimal targetPrice,
        BigDecimal price,
        String currency,
        Instant observedAt,
        OffsetDateTime departureAt,
        String departureOffset,
        OffsetDateTime returnAt,
        String returnOffset,
        Integer stayDays,
        Integer transfers,
        Integer returnTransfers,
        Integer outboundDurationMinutes,
        Integer returnDurationMinutes,
        String airline,
        String bookingUrl
) {
}
