package org.skywatch.skywatchapi.routes;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.skywatch.skywatchapi.routes.dto.RoutePageResponse;
import org.skywatch.skywatchapi.routes.dto.RouteResponse;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/routes")
@Tag(name = "Routes", description = "Manage watched flight routes")
public class RouteController {

    private static final int MAX_PAGE_SIZE = 100;

    private final RouteService service;
    private final UserService userService;

    public RouteController(RouteService service, UserService userService) {
        this.service = service;
        this.userService = userService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a route", description = "Creates a watched route for the user identified by the X-API-Key header.")
    @ApiResponse(responseCode = "201", description = "Route created")
    @ApiResponse(responseCode = "400", description = "Invalid route request")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    public RouteResponse create(@RequestBody @Valid CreateRouteRequest req,
                                @RequestHeader("X-API-Key") String apiKey) {
        UUID userId = userService.resolveUser(apiKey).getId();
        return toResponse(service.create(req, userId));
    }

    @GetMapping
    @Operation(summary = "List routes", description = "Returns the authenticated user's routes with optional active filtering and pagination.")
    @ApiResponse(responseCode = "200", description = "Routes returned")
    @ApiResponse(responseCode = "400", description = "Invalid pagination request")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    public RoutePageResponse list(@RequestParam(required = false) Boolean active,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestHeader("X-API-Key") String apiKey) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (size < 1) {
            throw new IllegalArgumentException("size must be greater than 0");
        }

        UUID userId = userService.resolveUser(apiKey).getId();
        Page<RouteResponse> routes = service.list(
                active,
                userId,
                PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE))
        ).map(this::toResponse);

        return new RoutePageResponse(
                routes.getContent(),
                routes.getNumber(),
                routes.getSize(),
                routes.getTotalElements(),
                routes.getTotalPages()
        );
    }

    @PostMapping("/{routeId}/pause")
    @Operation(summary = "Pause a route", description = "Marks one of the authenticated user's watched routes as inactive.")
    @ApiResponse(responseCode = "200", description = "Route paused")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public RouteResponse pause(@PathVariable UUID routeId,
                               @RequestHeader("X-API-Key") String apiKey) {
        UUID userId = userService.resolveUser(apiKey).getId();
        return toResponse(service.pause(routeId, userId));
    }

    @PostMapping("/{routeId}/resume")
    @Operation(summary = "Resume a route", description = "Marks one of the authenticated user's watched routes as active.")
    @ApiResponse(responseCode = "200", description = "Route resumed")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public RouteResponse resume(@PathVariable UUID routeId,
                                @RequestHeader("X-API-Key") String apiKey) {
        UUID userId = userService.resolveUser(apiKey).getId();
        return toResponse(service.resume(routeId, userId));
    }

    @DeleteMapping("/{routeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a route", description = "Deletes one of the authenticated user's watched routes.")
    @ApiResponse(responseCode = "204", description = "Route deleted")
    @ApiResponse(responseCode = "401", description = "Missing API key")
    @ApiResponse(responseCode = "403", description = "Route belongs to another user")
    @ApiResponse(responseCode = "404", description = "Route not found")
    public void delete(@PathVariable UUID routeId,
                       @RequestHeader("X-API-Key") String apiKey) {
        UUID userId = userService.resolveUser(apiKey).getId();
        service.delete(routeId, userId);
    }

    private RouteResponse toResponse(Route r) {
        return new RouteResponse(
                r.getId(),
                r.getOrigin(),
                r.getDestination(),
                r.getCabinClass(),
                r.getCurrency(),
                r.getTripType(),
                r.getDepartureMonth().toString(),
                r.getDepartureDateFrom(),
                r.getDepartureDateTo(),
                r.getReturnDateFrom(),
                r.getReturnDateTo(),
                r.getMinStayDays(),
                r.getMaxStayDays(),
                r.getMaxTransfers(),
                r.isActive(),
                r.getCreatedAt()
        );
    }
}
