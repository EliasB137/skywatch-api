package org.skywatch.skywatchapi.pricing;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.dto.LatestPriceResponse;
import org.skywatch.skywatchapi.pricing.dto.PriceHistoryEntryResponse;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteService;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/routes/{routeId}/prices")
@Tag(name = "Prices", description = "Read and refresh route prices")
public class PriceController {

    private final PriceSnapshotRepository repo;
    private final LatestPriceCache cache;
    private final RouteService routeService;
    private final UserService userService;
    private final PriceResponseFactory responses;
    private final PricingPoller pricingPoller;

    public PriceController(
            PriceSnapshotRepository repo,
            LatestPriceCache cache,
            RouteService routeService,
            UserService userService,
            PriceResponseFactory responses,
            PricingPoller pricingPoller
    ) {
        this.repo = repo;
        this.cache = cache;
        this.routeService = routeService;
        this.userService = userService;
        this.responses = responses;
        this.pricingPoller = pricingPoller;
    }

    @GetMapping("/latest")
    @Operation(summary = "Get latest price", description = "Returns the latest cached or stored price snapshot for a route.")
    @ApiResponse(responseCode = "200", description = "Latest price returned")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route or price snapshot not found")
    public LatestPriceResponse latest(@PathVariable UUID routeId,
                                      @RequestHeader("X-API-Key") String apiKey) {
        Route route = loadOwnedRoute(routeId, apiKey);
        return latest(route);
    }

    private LatestPriceResponse latest(Route route) {
        UUID routeId = route.getId();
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
    @Operation(summary = "Poll route prices", description = "Refreshes prices for a route and returns the latest known result.")
    @ApiResponse(responseCode = "200", description = "Route polled")
    @ApiResponse(responseCode = "400", description = "Price provider request failed")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public LatestPriceResponse pollNow(@PathVariable UUID routeId,
                                       @RequestHeader("X-API-Key") String apiKey) {
        Route route = loadOwnedRoute(routeId, apiKey);
        pricingPoller.pollRoute(route);
        return latest(route);
    }

    @GetMapping
    @Operation(summary = "Get price history", description = "Returns recent price history entries for a route.")
    @ApiResponse(responseCode = "200", description = "Price history returned")
    @ApiResponse(responseCode = "400", description = "Invalid history request")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public java.util.List<PriceHistoryEntryResponse> history(
            @PathVariable UUID routeId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "false") boolean includeRaw,
            @RequestHeader("X-API-Key") String apiKey
    ) {
        Route route = loadOwnedRoute(routeId, apiKey);
        return repo.findHistory(routeId, PageRequest.of(0, normalizeLimit(limit))).stream()
                .map(snapshot -> responses.toHistoryEntry(route, snapshot, includeRaw))
                .toList();
    }

    private Route loadOwnedRoute(UUID routeId, String apiKey) {
        return routeService.getOwnedRoute(routeId, userService.resolveUser(apiKey).getId());
    }

    private int normalizeLimit(int limit) {
        return Math.max(1, Math.min(limit, 200));
    }
}
// the @RequestParam annotaion :
// http://localhost:8080/routes/123/prices?limit=10
// get the 10 and if its not present it sets the default ot 50
