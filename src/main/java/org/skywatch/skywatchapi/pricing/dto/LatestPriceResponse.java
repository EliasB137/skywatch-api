package org.skywatch.skywatchapi.pricing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record LatestPriceResponse(
        UUID routeId,
        String monitoredDepartureMonth,
        LocalDate departureDateFrom,
        LocalDate departureDateTo,
        Integer maxTransfers,
        String provider,
        BigDecimal bestKnownFare,
        String currency,
        Instant observedAt
) {}
