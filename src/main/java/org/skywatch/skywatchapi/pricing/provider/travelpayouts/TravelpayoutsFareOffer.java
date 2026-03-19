package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;

public record TravelpayoutsFareOffer(
        BigDecimal amount,
        String currency,
        OffsetDateTime departureDate,
        OffsetDateTime returnDate,
        Integer transfers,
        Integer returnTransfers,
        Integer outboundDurationMinutes,
        Integer returnDurationMinutes,
        String airline,
        Instant expiresAt,
        String deepLink
) {

    public TravelpayoutsFareOffer {
        currency = currency == null ? null : currency.toUpperCase(Locale.ROOT);
    }
}
