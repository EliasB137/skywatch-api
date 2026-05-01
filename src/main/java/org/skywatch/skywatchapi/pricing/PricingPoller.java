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
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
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
    private final ObjectMapper objectMapper;
    private final Duration ttl;
    private final ExecutorService vexec = Executors.newVirtualThreadPerTaskExecutor();

    public PricingPoller(
            RouteRepository routeRepo,
            PriceSnapshotRepository snapshotRepo,
            PriceProvider provider,
            LatestPriceCache cache,
            AlertEngine alertEngine,
            ObjectMapper objectMapper,
            @Value("${skywatch.cache.latest-price-ttl-seconds:300}") long ttlSeconds
    ) {
        this.routeRepo = routeRepo;
        this.snapshotRepo = snapshotRepo;
        this.provider = provider;
        this.cache = cache;
        this.alertEngine = alertEngine;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    @Scheduled(fixedDelayString = "${skywatch.polling.fixed-delay-ms:60000}")
    public void poll() {
        List<Route> routes = routeRepo.findByActive(true);

        for (Route route : routes) {
            vexec.submit(() -> {
                try {
                    pollRoute(route);
                } catch (Exception ex) {
                    log.error("Polling failed for routeId={}", route.getId(), ex);
                }
            });
        }
    }

    void pollRoute(Route route) {
        PriceProvider.PriceRequest request = new PriceProvider.PriceRequest(
                route.getId(),
                route.getOrigin(),
                route.getDestination(),
                route.getCabinClass(),
                route.getCurrency(),
                route.getTripType(),
                route.getDepartureMonth()
                ,
                route.getDepartureDateFrom(),
                route.getDepartureDateTo(),
                route.getReturnDateFrom(),
                route.getReturnDateTo(),
                route.getMinStayDays(),
                route.getMaxStayDays(),
                route.getMaxTransfers()
        );

        PriceProvider.MarketSnapshot marketSnapshot = provider.fetchMarketSnapshot(request);
        List<PriceProvider.PriceOffer> matchingOffers = marketSnapshot.offers().stream()
                .filter(offer -> route.matchesOffer(
                        offer.departureAt(),
                        offer.returnAt(),
                        offer.transfers(),
                        offer.returnTransfers()
                ))
                .toList();

        if (matchingOffers.isEmpty()) {
            log.info(
                    "No matching fares available for routeId={} provider={} tripType={} month={} departureWindow={}..{} returnWindow={}..{} stay={}..{} maxTransfers={}",
                    route.getId(),
                    provider.name(),
                    route.getTripType(),
                    marketSnapshot.departureMonth(),
                    route.getDepartureDateFrom(),
                    route.getDepartureDateTo(),
                    route.getReturnDateFrom(),
                    route.getReturnDateTo(),
                    route.getMinStayDays(),
                    route.getMaxStayDays(),
                    route.getMaxTransfers()
            );
            return;
        }

        PriceProvider.PriceOffer bestMatchingOffer = matchingOffers.stream()
                .min(java.util.Comparator.comparing(PriceProvider.PriceOffer::amount))
                .orElseThrow();
        java.math.BigDecimal bestKnownFare = bestMatchingOffer.amount();

        PriceSnapshot snapshot = PriceSnapshot.of(
                route.getId(),
                provider.name(),
                bestKnownFare,
                marketSnapshot.currency(),
                marketSnapshot.observedAt(),
                marketSnapshot.rawJson()
        );

        snapshotRepo.save(snapshot);
        alertEngine.evaluate(route, snapshot, bestMatchingOffer);

        cache.put(route.getId(), serializeLatestPrice(route, marketSnapshot, bestKnownFare), ttl);
    }

    private String serializeLatestPrice(
            Route route,
            PriceProvider.MarketSnapshot marketSnapshot,
            java.math.BigDecimal bestKnownFare
    ) {
        try {
            LinkedHashMap<String, Object> latestPrice = new LinkedHashMap<>();
            latestPrice.put("routeId", route.getId());
            latestPrice.put("provider", provider.name());
            latestPrice.put("tripType", route.getTripType().name());
            latestPrice.put("departureMonth", route.getDepartureMonth().toString());
            latestPrice.put("departureDateFrom", route.getDepartureDateFrom());
            latestPrice.put("departureDateTo", route.getDepartureDateTo());
            latestPrice.put("returnDateFrom", route.getReturnDateFrom());
            latestPrice.put("returnDateTo", route.getReturnDateTo());
            latestPrice.put("minStayDays", route.getMinStayDays());
            latestPrice.put("maxStayDays", route.getMaxStayDays());
            latestPrice.put("maxTransfers", route.getMaxTransfers());
            latestPrice.put("bestKnownFare", bestKnownFare);
            latestPrice.put("currency", marketSnapshot.currency());
            latestPrice.put("observedAt", marketSnapshot.observedAt());

            return objectMapper.writeValueAsString(latestPrice);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize latest price cache entry", ex);
        }
    }
}
