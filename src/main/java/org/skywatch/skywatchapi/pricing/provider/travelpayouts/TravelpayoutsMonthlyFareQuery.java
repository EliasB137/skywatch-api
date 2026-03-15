package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import java.time.YearMonth;
import java.util.Locale;
import java.util.Objects;

public record TravelpayoutsMonthlyFareQuery(
        String origin,
        String destination,
        String currency,
        String cabinClass,
        YearMonth departureMonth,
        String market
) {

    public TravelpayoutsMonthlyFareQuery {
        origin = normalizeRequired(origin, "origin");
        destination = normalizeRequired(destination, "destination");
        currency = normalizeRequired(currency, "currency");
        cabinClass = normalizeRequired(cabinClass, "cabinClass");
        departureMonth = Objects.requireNonNull(departureMonth, "departureMonth must not be null");
        market = normalizeOptional(market);
    }

    public String requestCurrency() {
        return currency.toLowerCase(Locale.ROOT);
    }

    private static String normalizeRequired(String value, String fieldName) {
        String normalized = normalizeOptional(value);
        if (normalized == null) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return normalized.toUpperCase(Locale.ROOT);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
