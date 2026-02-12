package org.skywatch.skywatchapi.alerts;

import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.UUID;

@RestController
@RequestMapping("/routes/{routeId}/alerts")
public class AlertController {

    private final AlertRuleRepository repo;

    public AlertController(AlertRuleRepository repo) {
        this.repo = repo;
    }

    public record CreateAlertRequest(BigDecimal targetPrice, String currency, Integer cooldownMinutes) {}

    @PostMapping
    public AlertRule create(@PathVariable UUID routeId, @RequestBody CreateAlertRequest req) {
        int cd = req.cooldownMinutes() == null ? 60 : req.cooldownMinutes();
        return repo.save(AlertRule.create(routeId, req.targetPrice(), req.currency(), cd));
    }

    @GetMapping
    public java.util.List<AlertRule> list(@PathVariable UUID routeId) {
        return repo.findByRouteIdAndActiveTrue(routeId);
    }
}
