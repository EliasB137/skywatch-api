package org.skywatch.skywatchapi.pricing.dto;

import org.skywatch.skywatchapi.routes.RouteTripType;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PriceHistoryEntryResponse(
        Long snapshotId,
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
        Instant observedAt,
        int offerCount,
        List<PriceOfferResponse> topOffers,
        JsonNode raw
) {}
