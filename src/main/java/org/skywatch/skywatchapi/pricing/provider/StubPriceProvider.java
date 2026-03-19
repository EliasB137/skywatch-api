package org.skywatch.skywatchapi.pricing.provider;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Component
@Profile({"local", "docker", "test"})
@ConditionalOnProperty(
        prefix = "skywatch.pricing.providers.travelpayouts",
        name = "enabled",
        havingValue = "false",
        matchIfMissing = true
)
public class StubPriceProvider implements PriceProvider {

    private final ObjectMapper objectMapper;

    public StubPriceProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return "stub";
    }

    @Override
    public MarketSnapshot fetchMarketSnapshot(PriceRequest request) {
        Instant observedAt = Instant.now();
        OffsetDateTime firstDeparture = request.departureDateFrom()
                .atTime(9, 0)
                .atOffset(ZoneOffset.UTC);

        List<PriceOffer> offers = List.of(
                createOffer(request, firstDeparture, 0, 0, "ST", 320),
                createOffer(request, firstDeparture.plusDays(1), 1, 1, "ST", 295),
                createOffer(request, firstDeparture.plusDays(3), 0, 0, "ST", 340)
        );

        BigDecimal bestKnownFare = offers.stream()
                .map(PriceOffer::amount)
                .min(BigDecimal::compareTo)
                .orElse(null);

        return new MarketSnapshot(
                bestKnownFare,
                request.currency(),
                observedAt,
                request.departureMonth(),
                offers,
                serializeRawSnapshot(request, observedAt, offers, bestKnownFare),
                false
        );
    }

    private PriceOffer createOffer(
            PriceRequest request,
            OffsetDateTime departureAt,
            int outboundTransfers,
            int returnTransfers,
            String airline,
            int baseAmount
    ) {
        int variance = ThreadLocalRandom.current().nextInt(0, 21);
        OffsetDateTime returnAt = request.tripType().isRoundTrip()
                ? resolveReturnAt(request, departureAt, 3)
                : null;
        return new PriceOffer(
                BigDecimal.valueOf(baseAmount + variance),
                request.currency(),
                departureAt,
                returnAt,
                outboundTransfers,
                request.tripType().isRoundTrip() ? returnTransfers : null,
                estimateDurationMinutes(outboundTransfers, request.tripType().isRoundTrip() ? returnTransfers : null),
                airline,
                "/stub/offers/" + ThreadLocalRandom.current().nextInt(1000, 9999)
        );
    }

    private Integer estimateDurationMinutes(Integer outboundTransfers, Integer returnTransfers) {
        int outboundDuration = outboundTransfers != null && outboundTransfers > 0 ? 520 : 305;
        if (returnTransfers == null) {
            return outboundDuration;
        }
        int returnDuration = returnTransfers > 0 ? 560 : 320;
        return outboundDuration + returnDuration;
    }

    private OffsetDateTime resolveReturnAt(PriceRequest request, OffsetDateTime departureAt, int fallbackStayDays) {
        if (request.returnDateFrom() == null || request.returnDateTo() == null) {
            return null;
        }

        long minOffset = request.minStayDays() == null ? fallbackStayDays - 1L : request.minStayDays() - 1L;
        java.time.LocalDate candidate = departureAt.toLocalDate().plusDays(minOffset);
        if (candidate.isBefore(request.returnDateFrom())) {
            candidate = request.returnDateFrom();
        }
        if (candidate.isAfter(request.returnDateTo())) {
            candidate = request.returnDateTo();
        }

        return candidate.atTime(18, 0).atOffset(ZoneOffset.UTC);
    }

    private String serializeRawSnapshot(
            PriceRequest request,
            Instant observedAt,
            List<PriceOffer> offers,
            BigDecimal bestKnownFare
    ) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "provider", name(),
                    "routeId", request.routeId(),
                    "observedAt", observedAt,
                    "departureMonth", request.departureMonth(),
                    "bestKnownFare", bestKnownFare,
                    "offers", offers
            ));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize stub market snapshot", ex);
        }
    }
}
