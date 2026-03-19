package org.skywatch.skywatchapi.pricing.provider;

import org.skywatch.skywatchapi.routes.RouteTripType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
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
            RouteTripType tripType,
            YearMonth departureMonth,
            LocalDate departureDateFrom,
            LocalDate departureDateTo,
            LocalDate returnDateFrom,
            LocalDate returnDateTo,
            Integer minStayDays,
            Integer maxStayDays,
            Integer maxTransfers
    ) {
        public PriceRequest {
            routeId = Objects.requireNonNull(routeId, "routeId must not be null");
            origin = normalizeRequired(origin, "origin");
            destination = normalizeRequired(destination, "destination");
            cabinClass = normalizeRequired(cabinClass, "cabinClass");
            currency = normalizeRequired(currency, "currency");
            tripType = Objects.requireNonNull(tripType, "tripType must not be null");
            departureMonth = Objects.requireNonNull(departureMonth, "departureMonth must not be null");
            departureDateFrom = Objects.requireNonNull(departureDateFrom, "departureDateFrom must not be null");
            departureDateTo = Objects.requireNonNull(departureDateTo, "departureDateTo must not be null");
        }

        public List<YearMonth> departureMonths() {
            return enumerateMonths(departureDateFrom, departureDateTo);
        }

        public List<YearMonth> returnMonths() {
            if (returnDateFrom == null || returnDateTo == null) {
                return List.of();
            }
            return enumerateMonths(returnDateFrom, returnDateTo);
        }

        private static List<YearMonth> enumerateMonths(LocalDate from, LocalDate to) {
            YearMonth start = YearMonth.from(from);
            YearMonth end = YearMonth.from(to);
            ArrayList<YearMonth> months = new ArrayList<>();
            for (YearMonth current = start; !current.isAfter(end); current = current.plusMonths(1)) {
                months.add(current);
            }
            return List.copyOf(months);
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
            Integer returnTransfers,
            Integer outboundDurationMinutes,
            Integer returnDurationMinutes,
            String airline,
            String deepLink
    ) {
        public PriceOffer {
            currency = currency == null ? null : currency.toUpperCase(Locale.ROOT);
        }
    }
}
