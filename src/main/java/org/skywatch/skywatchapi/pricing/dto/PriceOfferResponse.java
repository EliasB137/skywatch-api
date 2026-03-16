package org.skywatch.skywatchapi.pricing.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record PriceOfferResponse(
        BigDecimal price,
        String currency,
        OffsetDateTime departureAt,
        OffsetDateTime returnAt,
        Integer transfers,
        String airline,
        String deepLink
) {}
