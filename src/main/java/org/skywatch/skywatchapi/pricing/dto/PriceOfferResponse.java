package org.skywatch.skywatchapi.pricing.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;

public record PriceOfferResponse(
        BigDecimal price,
        String currency,
        OffsetDateTime departureAt,
        OffsetDateTime returnAt,
        Integer transfers,
        String airline,
        String gate,
        String originAirport,
        String destinationAirport,
        Integer durationMinutes,
        Instant expiresAt,
        String providerLinkPath,
        String bookingUrl
) {}
