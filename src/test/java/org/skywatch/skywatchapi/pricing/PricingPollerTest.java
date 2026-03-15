package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.skywatch.skywatchapi.alerts.AlertEngine;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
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

    @Test
    void pollRoutePersistsBestKnownFareAndCachesLatestPrice() {
        RouteRepository routeRepository = mock(RouteRepository.class);
        PriceSnapshotRepository snapshotRepository = mock(PriceSnapshotRepository.class);
        PriceProvider provider = mock(PriceProvider.class);
        LatestPriceCache cache = mock(LatestPriceCache.class);
        AlertEngine alertEngine = mock(AlertEngine.class);

        PricingPoller poller = new PricingPoller(routeRepository, snapshotRepository, provider, cache, alertEngine, 300, 1);

        UUID routeId = UUID.randomUUID();
        Route route = mock(Route.class);
        when(route.getId()).thenReturn(routeId);
        when(route.getOrigin()).thenReturn("TLV");
        when(route.getDestination()).thenReturn("LON");
        when(route.getCabinClass()).thenReturn("ECONOMY");
        when(route.getCurrency()).thenReturn("USD");

        Instant observedAt = Instant.parse("2026-03-15T10:15:30Z");
        PriceProvider.MarketSnapshot marketSnapshot = new PriceProvider.MarketSnapshot(
                new BigDecimal("199.99"),
                "USD",
                observedAt,
                YearMonth.of(2026, 4),
                List.of(new PriceProvider.PriceOffer(
                        new BigDecimal("199.99"),
                        "USD",
                        null,
                        null,
                        0,
                        "LY",
                        "/search/example"
                )),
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
        verify(cache).put(
                eq(routeId),
                eq("{\"routeId\":\"" + routeId + "\",\"amount\":\"199.99\",\"currency\":\"USD\",\"observedAt\":\"2026-03-15T10:15:30Z\"}"),
                eq(Duration.ofSeconds(300))
        );

        ArgumentCaptor<PriceProvider.PriceRequest> requestCaptor = ArgumentCaptor.forClass(PriceProvider.PriceRequest.class);
        verify(provider).fetchMarketSnapshot(requestCaptor.capture());
        assertThat(requestCaptor.getValue().departureMonth()).isEqualTo(YearMonth.now(ZoneOffset.UTC).plusMonths(1));
    }

    @Test
    void pollRouteSkipsPersistenceWhenNoBestKnownFareIsAvailable() {
        RouteRepository routeRepository = mock(RouteRepository.class);
        PriceSnapshotRepository snapshotRepository = mock(PriceSnapshotRepository.class);
        PriceProvider provider = mock(PriceProvider.class);
        LatestPriceCache cache = mock(LatestPriceCache.class);
        AlertEngine alertEngine = mock(AlertEngine.class);

        PricingPoller poller = new PricingPoller(routeRepository, snapshotRepository, provider, cache, alertEngine, 300, 1);

        Route route = mock(Route.class);
        when(route.getId()).thenReturn(UUID.randomUUID());
        when(route.getOrigin()).thenReturn("TLV");
        when(route.getDestination()).thenReturn("LON");
        when(route.getCabinClass()).thenReturn("ECONOMY");
        when(route.getCurrency()).thenReturn("USD");

        when(provider.name()).thenReturn("travelpayouts");
        when(provider.fetchMarketSnapshot(any(PriceProvider.PriceRequest.class))).thenReturn(
                new PriceProvider.MarketSnapshot(
                        null,
                        "USD",
                        Instant.parse("2026-03-15T10:15:30Z"),
                        YearMonth.of(2026, 4),
                        List.of(),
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
