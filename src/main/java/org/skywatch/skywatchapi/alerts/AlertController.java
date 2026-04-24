package org.skywatch.skywatchapi.alerts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.skywatch.skywatchapi.alerts.dto.AlertResponse;
import org.skywatch.skywatchapi.alerts.dto.CreateAlertRequest;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/routes/{routeId}/alerts")
@Tag(name = "Alerts", description = "Manage route alert rules")
public class AlertController {

    private final AlertService alertService;
    private final UserService userService;

    public AlertController(AlertService alertService, UserService userService) {
        this.alertService = alertService;
        this.userService = userService;
    }

    @PostMapping
    @Operation(summary = "Create an alert", description = "Creates a price alert rule for a route.")
    @ApiResponse(responseCode = "200", description = "Alert created")
    @ApiResponse(responseCode = "400", description = "Invalid alert request")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public AlertResponse create(@PathVariable UUID routeId,
                                @RequestBody @Valid CreateAlertRequest req,
                                @RequestHeader("X-API-Key") String apiKey) {
        UUID userId = userService.resolveUser(apiKey).getId();
        return toResponse(alertService.create(routeId, req, userId));
    }

    @GetMapping
    @Operation(summary = "List alerts", description = "Returns active alert rules for a route.")
    @ApiResponse(responseCode = "200", description = "Alerts returned")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public List<AlertResponse> list(@PathVariable UUID routeId,
                                    @RequestHeader("X-API-Key") String apiKey) {
        UUID userId = userService.resolveUser(apiKey).getId();
        return alertService.list(routeId, userId).stream()
                .map(this::toResponse)
                .toList();
    }

    private AlertResponse toResponse(AlertRule alert) {
        return new AlertResponse(
                alert.getId(),
                alert.getRouteId(),
                alert.isActive(),
                alert.getTargetPrice(),
                alert.getCurrency(),
                alert.getCooldownMinutes(),
                alert.getLastTriggeredAt(),
                alert.getCreatedAt()
        );
    }
}
