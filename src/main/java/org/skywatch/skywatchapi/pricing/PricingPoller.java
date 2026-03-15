package org.skywatch.skywatchapi.pricing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.skywatch.skywatchapi.alerts.AlertEngine;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class PricingPoller {

    private static final Logger log = LoggerFactory.getLogger(PricingPoller.class);

    private final RouteRepository routeRepo;
    private final PriceSnapshotRepository snapshotRepo;
    private final PriceProvider provider;
    private final LatestPriceCache cache;
    private final AlertEngine alertEngine;
    private final Duration ttl;
    private final int departureMonthOffset;
    private final ExecutorService vexec = Executors.newVirtualThreadPerTaskExecutor();

    public PricingPoller(
            RouteRepository routeRepo,
            PriceSnapshotRepository snapshotRepo,
            PriceProvider provider,
            LatestPriceCache cache,
            AlertEngine alertEngine,
            @Value("${skywatch.cache.latest-price-ttl-seconds:300}") long ttlSeconds,
            @Value("${skywatch.pricing.departure-month-offset:1}") int departureMonthOffset
    ) {
        this.routeRepo = routeRepo;
        this.snapshotRepo = snapshotRepo;
        this.provider = provider;
        this.cache = cache;
        this.alertEngine = alertEngine;
        this.ttl = Duration.ofSeconds(ttlSeconds);
        this.departureMonthOffset = departureMonthOffset;
    }

    @Scheduled(fixedDelayString = "${skywatch.polling.fixed-delay-ms:60000}")
    public void poll() {
        List<Route> routes = routeRepo.findAll().stream().filter(Route::isActive).toList();

        for (Route route : routes) {
            vexec.submit(() -> pollRoute(route));
        }
    }

    void pollRoute(Route route) {
        PriceProvider.PriceRequest request = new PriceProvider.PriceRequest(
                route.getId(),
                route.getOrigin(),
                route.getDestination(),
                route.getCabinClass(),
                route.getCurrency(),
                resolveDepartureMonth()
        );

        PriceProvider.MarketSnapshot marketSnapshot = provider.fetchMarketSnapshot(request);
        if (marketSnapshot.bestKnownFare() == null) {
            log.info(
                    "No market fares available for routeId={} provider={} month={}",
                    route.getId(),
                    provider.name(),
                    marketSnapshot.departureMonth()
            );
            return;
        }

        PriceSnapshot snapshot = PriceSnapshot.of(
                route.getId(),
                provider.name(),
                marketSnapshot.bestKnownFare(),
                marketSnapshot.currency(),
                marketSnapshot.observedAt(),
                marketSnapshot.rawJson()
        );

        snapshotRepo.save(snapshot);
        alertEngine.evaluate(snapshot);

        String json = "{\"routeId\":\"" + route.getId()
                + "\",\"amount\":\"" + marketSnapshot.bestKnownFare()
                + "\",\"currency\":\"" + marketSnapshot.currency()
                + "\",\"observedAt\":\"" + marketSnapshot.observedAt()
                + "\"}";
        cache.put(route.getId(), json, ttl);
    }

    private YearMonth resolveDepartureMonth() {
        return YearMonth.now(ZoneOffset.UTC).plusMonths(departureMonthOffset);
    }
}
