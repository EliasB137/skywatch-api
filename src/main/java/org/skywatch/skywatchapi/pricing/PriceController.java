package org.skywatch.skywatchapi.pricing;

import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/routes/{routeId}/prices")
public class PriceController {

    private final PriceSnapshotRepository repo;
    private final LatestPriceCache cache;

    public PriceController(PriceSnapshotRepository repo, LatestPriceCache cache) {
        this.repo = repo;
        this.cache = cache;
    }

    @GetMapping("/latest")
    public String latest(@PathVariable UUID routeId) {
        String cached = cache.get(routeId);
        if (cached != null) return cached;

        return repo.findTopByRouteIdOrderByObservedAtDesc(routeId)
                .map(s -> "{\"routeId\":\"" + routeId + "\",\"amount\":\"" + s.getPriceAmount() + "\",\"currency\":\"" + s.getCurrency() + "\",\"observedAt\":\"" + s.getObservedAt() + "\"}")
                .orElse("{}");
    }

    @GetMapping
    public java.util.List<PriceSnapshot> history(@PathVariable UUID routeId, @RequestParam(defaultValue = "50") int limit) {
        return repo.findHistory(routeId, PageRequest.of(0, Math.min(limit, 200)));
    }
}
// the @RequestParam annotaion :
// http://localhost:8080/routes/123/prices?limit=10
// get the 10 and if its not present it sets the default ot 50