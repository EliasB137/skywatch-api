package org.skywatch.skywatchapi.pricing;

import org.skywatch.skywatchapi.alerts.AlertEngine;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class PricingPoller {

    private final RouteRepository routeRepo;
    private final PriceSnapshotRepository snapshotRepo;
    private final PriceProvider provider;
    private final LatestPriceCache cache;
    private final AlertEngine alertEngine;

    private final Duration ttl;
    private final ExecutorService vexec = Executors.newVirtualThreadPerTaskExecutor();

    public PricingPoller(
            RouteRepository routeRepo,
            PriceSnapshotRepository snapshotRepo,
            PriceProvider provider,
            LatestPriceCache cache,
            AlertEngine alertEngine,
            @Value("${skywatch.cache.latest-price-ttl-seconds:300}") long ttlSeconds
    ) {
        this.routeRepo = routeRepo;
        this.snapshotRepo = snapshotRepo;
        this.provider = provider;
        this.cache = cache;
        this.alertEngine = alertEngine;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    @Scheduled(fixedDelayString = "${skywatch.polling.fixed-delay-ms:60000}")
    public void poll() {
        List<Route> routes = routeRepo.findAll().stream().filter(Route::isActive).toList();

        for (Route r : routes) {
            vexec.submit(() -> pollOne(r));
        }
    }

    private void pollOne(Route r) {
        var q = provider.quote(r.getId(), r.getOrigin(), r.getDestination(), r.getCabinClass(), r.getCurrency());

        PriceSnapshot s = PriceSnapshot.of(
                r.getId(),
                provider.name(),
                q.amount(),
                q.currency(),
                q.observedAt(),
                q.raw()
        );

        snapshotRepo.save(s);
        alertEngine.evaluate(s);
        String json = "{\"routeId\":\"" + r.getId() + "\",\"amount\":\"" + q.amount() + "\",\"currency\":\"" + q.currency() + "\",\"observedAt\":\"" + q.observedAt() + "\"}";
        cache.put(r.getId(), json, ttl);
    }
}
