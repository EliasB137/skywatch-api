package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;

public record TravelpayoutsMarketSnapshot(
        String provider,
        Instant observedAt,
        YearMonth departureMonth,
        BigDecimal bestKnownFare,
        List<TravelpayoutsFareOffer> offers,
        String rawJson,
        boolean cached
) {

    public TravelpayoutsMarketSnapshot {
        provider = Objects.requireNonNull(provider, "provider must not be null");
        observedAt = Objects.requireNonNull(observedAt, "observedAt must not be null");
        departureMonth = Objects.requireNonNull(departureMonth, "departureMonth must not be null");
        offers = List.copyOf(offers);
        rawJson = Objects.requireNonNull(rawJson, "rawJson must not be null");
    }
}
