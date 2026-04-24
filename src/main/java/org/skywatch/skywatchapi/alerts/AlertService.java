package org.skywatch.skywatchapi.alerts;

import org.skywatch.skywatchapi.alerts.dto.CreateAlertRequest;
import org.skywatch.skywatchapi.routes.RouteService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AlertService {

    private static final int DEFAULT_COOLDOWN_MINUTES = 60;

    private final AlertRuleRepository repository;
    private final RouteService routeService;

    public AlertService(AlertRuleRepository repository, RouteService routeService) {
        this.repository = repository;
        this.routeService = routeService;
    }

    @Transactional
    public AlertRule create(UUID routeId, CreateAlertRequest request, UUID userId) {
        routeService.getOwnedRoute(routeId, userId);
        int cooldownMinutes = request.cooldownMinutes() == null
                ? DEFAULT_COOLDOWN_MINUTES
                : request.cooldownMinutes();

        return repository.save(AlertRule.create(
                routeId,
                request.targetPrice(),
                request.currency().toUpperCase(Locale.ROOT),
                cooldownMinutes
        ));
    }

    @Transactional(readOnly = true)
    public List<AlertRule> list(UUID routeId, UUID userId) {
        routeService.getOwnedRoute(routeId, userId);
        return repository.findByRouteIdAndActiveTrue(routeId);
    }
}
