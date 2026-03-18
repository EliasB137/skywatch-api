package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.skywatch.skywatchapi.alerts.AlertEngine;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PricingPollerTest {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @Test
    void pollRoutePersistsBestKnownFareAndCachesLatestPrice() throws Exception {
        RouteRepository routeRepository = mock(RouteRepository.class);
        PriceSnapshotRepository snapshotRepository = mock(PriceSnapshotRepository.class);
        PriceProvider provider = mock(PriceProvider.class);
        LatestPriceCache cache = mock(LatestPriceCache.class);
        AlertEngine alertEngine = mock(AlertEngine.class);

        PricingPoller poller = new PricingPoller(routeRepository, snapshotRepository, provider, cache, alertEngine, JSON_MAPPER, 300);

        UUID routeId = UUID.randomUUID();
        YearMonth departureMonth = YearMonth.of(2026, 4);
        Route route = Route.create(
                "TLV",
                "LON",
                "ECONOMY",
                "USD",
                departureMonth,
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 4, 20),
                1
        );
        ReflectionTestUtils.setField(route, "id", routeId);

        Instant observedAt = Instant.parse("2026-03-15T10:15:30Z");
        PriceProvider.MarketSnapshot marketSnapshot = new PriceProvider.MarketSnapshot(
                new BigDecimal("149.99"),
                "USD",
                observedAt,
                YearMonth.of(2026, 4),
                List.of(
                        new PriceProvider.PriceOffer(
                                new BigDecimal("149.99"),
                                "USD",
                                OffsetDateTime.parse("2026-04-11T09:00:00Z"),
                                null,
                                2,
                                "LY",
                                "/search/too-many-transfers"
                        ),
                        new PriceProvider.PriceOffer(
                                new BigDecimal("199.99"),
                                "USD",
                                OffsetDateTime.parse("2026-04-12T09:00:00Z"),
                                null,
                                1,
                                "LY",
                                "/search/matching-offer"
                        ),
                        new PriceProvider.PriceOffer(
                                new BigDecimal("99.99"),
                                "USD",
                                OffsetDateTime.parse("2026-04-25T09:00:00Z"),
                                null,
                                0,
                                "LY",
                                "/search/outside-window"
                        )
                ),
                "{\"data\":[]}",
                true
        );
        when(provider.name()).thenReturn("travelpayouts");
        when(provider.fetchMarketSnapshot(any(PriceProvider.PriceRequest.class))).thenReturn(marketSnapshot);
        when(snapshotRepository.save(any(PriceSnapshot.class))).thenAnswer(invocation -> invocation.getArgument(0));

        poller.pollRoute(route);

        ArgumentCaptor<PriceSnapshot> snapshotCaptor = ArgumentCaptor.forClass(PriceSnapshot.class);
        verify(snapshotRepository).save(snapshotCaptor.capture());
        PriceSnapshot saved = snapshotCaptor.getValue();
        assertThat(saved.getRouteId()).isEqualTo(routeId);
        assertThat(saved.getProvider()).isEqualTo("travelpayouts");
        assertThat(saved.getPriceAmount()).isEqualByComparingTo("199.99");
        assertThat(saved.getCurrency()).isEqualTo("USD");
        assertThat(saved.getObservedAt()).isEqualTo(observedAt);
        assertThat(saved.getRaw()).isEqualTo("{\"data\":[]}");

        verify(alertEngine).evaluate(saved);
        ArgumentCaptor<String> cacheJsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(cache).put(eq(routeId), cacheJsonCaptor.capture(), eq(Duration.ofSeconds(300)));

        JsonNode cacheJson = JSON_MAPPER.readTree(cacheJsonCaptor.getValue());
        assertThat(cacheJson.path("routeId").asText()).isEqualTo(routeId.toString());
        assertThat(cacheJson.path("provider").asText()).isEqualTo("travelpayouts");
        assertThat(cacheJson.path("departureMonth").asText()).isEqualTo("2026-04");
        assertThat(cacheJson.path("departureDateFrom").asText()).isEqualTo("2026-04-10");
        assertThat(cacheJson.path("departureDateTo").asText()).isEqualTo("2026-04-20");
        assertThat(cacheJson.path("maxTransfers").asInt()).isEqualTo(1);
        assertThat(cacheJson.path("bestKnownFare").decimalValue()).isEqualByComparingTo("199.99");
        assertThat(cacheJson.path("currency").asText()).isEqualTo("USD");
        assertThat(cacheJson.path("observedAt").asText()).isEqualTo("2026-03-15T10:15:30Z");

        ArgumentCaptor<PriceProvider.PriceRequest> requestCaptor = ArgumentCaptor.forClass(PriceProvider.PriceRequest.class);
        verify(provider).fetchMarketSnapshot(requestCaptor.capture());
        assertThat(requestCaptor.getValue().departureMonth()).isEqualTo(departureMonth);
    }

    @Test
    void pollRouteSkipsPersistenceWhenNoOffersMatchTripWindow() {
        RouteRepository routeRepository = mock(RouteRepository.class);
        PriceSnapshotRepository snapshotRepository = mock(PriceSnapshotRepository.class);
        PriceProvider provider = mock(PriceProvider.class);
        LatestPriceCache cache = mock(LatestPriceCache.class);
        AlertEngine alertEngine = mock(AlertEngine.class);

        PricingPoller poller = new PricingPoller(routeRepository, snapshotRepository, provider, cache, alertEngine, JSON_MAPPER, 300);

        Route route = Route.create(
                "TLV",
                "LON",
                "ECONOMY",
                "USD",
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 4, 20),
                0
        );
        ReflectionTestUtils.setField(route, "id", UUID.randomUUID());

        when(provider.name()).thenReturn("travelpayouts");
        when(provider.fetchMarketSnapshot(any(PriceProvider.PriceRequest.class))).thenReturn(
                new PriceProvider.MarketSnapshot(
                        new BigDecimal("149.99"),
                        "USD",
                        Instant.parse("2026-03-15T10:15:30Z"),
                        YearMonth.of(2026, 4),
                        List.of(
                                new PriceProvider.PriceOffer(
                                        new BigDecimal("149.99"),
                                        "USD",
                                        OffsetDateTime.parse("2026-04-14T09:00:00Z"),
                                        null,
                                        2,
                                        "LY",
                                        "/search/no-match"
                                )
                        ),
                        "{\"data\":[]}",
                        true
                )
        );

        poller.pollRoute(route);

        verify(snapshotRepository, never()).save(any());
        verify(alertEngine, never()).evaluate(any());
        verify(cache, never()).put(any(), any(), any());
    }
}
