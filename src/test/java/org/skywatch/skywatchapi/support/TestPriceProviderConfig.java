package org.skywatch.skywatchapi.support;

import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@TestConfiguration(proxyBeanMethods = false)
public class TestPriceProviderConfig {

    @Bean
    @Primary
    PriceProvider integrationTestPriceProvider() {
        return new PriceProvider() {
            @Override
            public String name() {
                return "integration-test-provider";
            }

            @Override
            public MarketSnapshot fetchMarketSnapshot(PriceRequest request) {
                OffsetDateTime departureAt = request.departureDateFrom()
                        .atTime(9, 0)
                        .atOffset(ZoneOffset.UTC);
                OffsetDateTime returnAt = request.tripType().isRoundTrip()
                        ? request.returnDateFrom().atTime(18, 0).atOffset(ZoneOffset.UTC)
                        : null;

                List<PriceOffer> offers = List.of(
                        new PriceOffer(new BigDecimal("199.99"), request.currency(), departureAt, returnAt, 0, request.tripType().isRoundTrip() ? 0 : null, 320, request.tripType().isRoundTrip() ? 300 : null, "IT", "/offers/199"),
                        new PriceOffer(new BigDecimal("249.99"), request.currency(), departureAt.plusDays(2), returnAt == null ? null : returnAt.plusDays(2), 1, request.tripType().isRoundTrip() ? 1 : null, 480, request.tripType().isRoundTrip() ? 430 : null, "IT", "/offers/249")
                );

                return new MarketSnapshot(
                        new BigDecimal("199.99"),
                        request.currency(),
                        Instant.parse("2026-03-16T08:30:00Z"),
                        request.departureMonth(),
                        offers,
                        "{\"provider\":\"integration-test-provider\",\"cached\":false}",
                        false
                );
            }
        };
    }
}
