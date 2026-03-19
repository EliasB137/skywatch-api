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
        Integer returnTransfers,
        Integer stayDays,
        String airline,
        String originAirport,
        String destinationAirport,
        Integer outboundDurationMinutes,
        Integer returnDurationMinutes,
        Instant expiresAt,
        String providerLinkPath,
        String bookingUrl
) {}
