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
        OffsetDateTime firstDeparture = request.departureMonth()
                .atDay(10)
                .atTime(9, 0)
                .atOffset(ZoneOffset.UTC);

        List<PriceOffer> offers = List.of(
                createOffer(request.currency(), firstDeparture, 0, "ST", 320),
                createOffer(request.currency(), firstDeparture.plusDays(3), 1, "ST", 295),
                createOffer(request.currency(), firstDeparture.plusDays(7), 0, "ST", 340)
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
            String currency,
            OffsetDateTime departureAt,
            int transfers,
            String airline,
            int baseAmount
    ) {
        int variance = ThreadLocalRandom.current().nextInt(0, 21);
        return new PriceOffer(
                BigDecimal.valueOf(baseAmount + variance),
                currency,
                departureAt,
                null,
                transfers,
                airline,
                "/stub/offers/" + ThreadLocalRandom.current().nextInt(1000, 9999)
        );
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
