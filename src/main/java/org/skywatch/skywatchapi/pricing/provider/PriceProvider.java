package org.skywatch.skywatchapi.pricing.provider;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public interface PriceProvider {
    String name();

    MarketSnapshot fetchMarketSnapshot(PriceRequest request);

    record PriceRequest(
            UUID routeId,
            String origin,
            String destination,
            String cabinClass,
            String currency,
            YearMonth departureMonth
    ) {
        public PriceRequest {
            routeId = Objects.requireNonNull(routeId, "routeId must not be null");
            origin = normalizeRequired(origin, "origin");
            destination = normalizeRequired(destination, "destination");
            cabinClass = normalizeRequired(cabinClass, "cabinClass");
            currency = normalizeRequired(currency, "currency");
            departureMonth = Objects.requireNonNull(departureMonth, "departureMonth must not be null");
        }

        private static String normalizeRequired(String value, String fieldName) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(fieldName + " must not be blank");
            }
            return value.trim().toUpperCase(Locale.ROOT);
        }
    }

    record MarketSnapshot(
            BigDecimal bestKnownFare,
            String currency,
            Instant observedAt,
            YearMonth departureMonth,
            List<PriceOffer> offers,
            String rawJson,
            boolean cached
    ) {
        public MarketSnapshot {
            observedAt = Objects.requireNonNull(observedAt, "observedAt must not be null");
            departureMonth = Objects.requireNonNull(departureMonth, "departureMonth must not be null");
            offers = List.copyOf(offers);
            rawJson = Objects.requireNonNull(rawJson, "rawJson must not be null");
            currency = currency == null ? null : currency.toUpperCase(Locale.ROOT);
        }
    }

    record PriceOffer(
            BigDecimal amount,
            String currency,
            OffsetDateTime departureAt,
            OffsetDateTime returnAt,
            Integer transfers,
            String airline,
            String deepLink
    ) {
        public PriceOffer {
            currency = currency == null ? null : currency.toUpperCase(Locale.ROOT);
        }
    }
}
