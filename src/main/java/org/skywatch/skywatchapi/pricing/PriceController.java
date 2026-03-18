package org.skywatch.skywatchapi.pricing;

import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.dto.LatestPriceResponse;
import org.skywatch.skywatchapi.pricing.dto.PriceHistoryEntryResponse;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/routes/{routeId}/prices")
public class PriceController {

    private final PriceSnapshotRepository repo;
    private final LatestPriceCache cache;
    private final RouteRepository routeRepo;
    private final PriceResponseFactory responses;
    private final PricingPoller pricingPoller;

    public PriceController(
            PriceSnapshotRepository repo,
            LatestPriceCache cache,
            RouteRepository routeRepo,
            PriceResponseFactory responses,
            PricingPoller pricingPoller
    ) {
        this.repo = repo;
        this.cache = cache;
        this.routeRepo = routeRepo;
        this.responses = responses;
        this.pricingPoller = pricingPoller;
    }

    @GetMapping("/latest")
    public LatestPriceResponse latest(@PathVariable UUID routeId) {
        Route route = loadRoute(routeId);
        String cached = cache.get(routeId);
        if (cached != null) {
            LatestPriceResponse cachedResponse = responses.fromCached(route, cached);
            if (cachedResponse.bestKnownFare() != null && cachedResponse.observedAt() != null) {
                return cachedResponse;
            }
        }

        return repo.findTopByRouteIdOrderByObservedAtDesc(routeId)
                .map(snapshot -> responses.fromSnapshot(route, snapshot))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No price snapshots found for route"));
    }

    @PostMapping("/poll")
    public LatestPriceResponse pollNow(@PathVariable UUID routeId) {
        Route route = loadRoute(routeId);
        pricingPoller.pollRoute(route);
        return latest(routeId);
    }

    @GetMapping
    public java.util.List<PriceHistoryEntryResponse> history(
            @PathVariable UUID routeId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "false") boolean includeRaw
    ) {
        Route route = loadRoute(routeId);
        return repo.findHistory(routeId, PageRequest.of(0, normalizeLimit(limit))).stream()
                .map(snapshot -> responses.toHistoryEntry(route, snapshot, includeRaw))
                .toList();
    }

    private Route loadRoute(UUID routeId) {
        return routeRepo.findById(routeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Route not found"));
    }

    private int normalizeLimit(int limit) {
        return Math.max(1, Math.min(limit, 200));
    }
}
// the @RequestParam annotaion :
// http://localhost:8080/routes/123/prices?limit=10
// get the 10 and if its not present it sets the default ot 50
