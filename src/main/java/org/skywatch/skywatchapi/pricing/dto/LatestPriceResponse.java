package org.skywatch.skywatchapi.pricing.dto;

import org.skywatch.skywatchapi.routes.RouteTripType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record LatestPriceResponse(
        UUID routeId,
        RouteTripType tripType,
        String monitoredDepartureMonth,
        LocalDate departureDateFrom,
        LocalDate departureDateTo,
        LocalDate returnDateFrom,
        LocalDate returnDateTo,
        Integer minStayDays,
        Integer maxStayDays,
        Integer maxTransfers,
        String provider,
        BigDecimal bestKnownFare,
        String currency,
        Instant observedAt
) {}
