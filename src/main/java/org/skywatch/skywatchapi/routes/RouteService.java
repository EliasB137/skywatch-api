package org.skywatch.skywatchapi.routes;

import org.skywatch.skywatchapi.alerts.AlertRuleRepository;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class RouteService {

    private final RouteRepository repo;
    private final AlertRuleRepository alertRules;
    private final LatestPriceCache latestPriceCache;
    private final int defaultDepartureMonthOffset;

    @Autowired
    public RouteService(
            RouteRepository repo,
            AlertRuleRepository alertRules,
            LatestPriceCache latestPriceCache,
            @Value("${skywatch.pricing.departure-month-offset:1}") int defaultDepartureMonthOffset
    ) {
        this.repo = repo;
        this.alertRules = alertRules;
        this.latestPriceCache = latestPriceCache;
        this.defaultDepartureMonthOffset = defaultDepartureMonthOffset;
    }

    @Transactional
    public Route create(CreateRouteRequest req, UUID userId) {
        String origin = req.origin().toUpperCase();
        String destination = req.destination().toUpperCase();
        String cabin = req.cabinClass().toUpperCase();
        String currency = req.currency().toUpperCase();
        ResolvedTripWatch tripWatch = resolveTripWatch(req);

        if (origin.equals(destination)) {
            throw new IllegalArgumentException("origin and destination must differ");
        }

        repo.findByOriginAndDestinationAndCabinClassAndCurrencyAndTripTypeAndDepartureDateFromAndDepartureDateToAndReturnDateFromAndReturnDateToAndMinStayDaysAndMaxStayDaysAndMaxTransfersAndCreatedBy(
                        origin, destination, cabin, currency,
                        tripWatch.tripType(),
                        tripWatch.departureDateFrom(), tripWatch.departureDateTo(),
                        tripWatch.returnDateFrom(), tripWatch.returnDateTo(),
                        tripWatch.minStayDays(), tripWatch.maxStayDays(), tripWatch.maxTransfers(),
                        userId
                )
                .ifPresent(route -> {
                    throw new IllegalStateException("route already exists");
                });

        Route route = Route.create(
                origin, destination, cabin, currency,
                tripWatch.tripType(), tripWatch.departureMonth(),
                tripWatch.departureDateFrom(), tripWatch.departureDateTo(),
                tripWatch.returnDateFrom(), tripWatch.returnDateTo(),
                tripWatch.minStayDays(), tripWatch.maxStayDays(), tripWatch.maxTransfers()
        );
        route.setCreatedBy(userId);

        try {
            return repo.save(route);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException("route already exists");
        }
    }

    @Transactional(readOnly = true)
    public Page<Route> list(Boolean active, UUID userId, Pageable pageable) {
        return active == null
                ? repo.findByCreatedBy(userId, pageable)
                : repo.findByActiveAndCreatedBy(active, userId, pageable);
    }

    @Transactional(readOnly = true)
    public Route getOwnedRoute(UUID routeId, UUID userId) {
        Route route = loadRoute(routeId);
        checkOwnership(route, userId);
        return route;
    }

    @Transactional
    public Route pause(UUID routeId, UUID userId) {
        Route route = loadRoute(routeId);
        checkOwnership(route, userId);
        route.pause();
        return repo.save(route);
    }

    @Transactional
    public Route resume(UUID routeId, UUID userId) {
        Route route = loadRoute(routeId);
        checkOwnership(route, userId);
        route.resume();
        return repo.save(route);
    }

    @Transactional
    public void delete(UUID routeId, UUID userId) {
        Route route = loadRoute(routeId);
        checkOwnership(route, userId);
        alertRules.deleteByRouteId(routeId);
        repo.deleteById(routeId);
        repo.flush();
        if (latestPriceCache != null) {
            // LatestPriceCache.evict deletes the Redis key latest_price:{routeId}.
            latestPriceCache.evict(routeId);
        }
    }

    private void checkOwnership(Route route, UUID userId) {
        if (!userId.equals(route.getCreatedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
    }

    private ResolvedTripWatch resolveTripWatch(CreateRouteRequest req) {
        RouteTripType tripType = resolveTripType(req);
        YearMonth departureMonth = resolveDepartureMonth(
                req.departureMonth(),
                req.departureDateFrom(),
                req.departureDateTo()
        );
        LocalDate departureDateFrom = req.departureDateFrom() != null
                ? req.departureDateFrom()
                : departureMonth.atDay(1);
        LocalDate departureDateTo = req.departureDateTo() != null
                ? req.departureDateTo()
                : departureMonth.atEndOfMonth();

        if (departureDateFrom.isAfter(departureDateTo)) {
            throw new IllegalArgumentException("departureDateFrom must be on or before departureDateTo");
        }

        if (req.departureMonth() != null && !req.departureMonth().isBlank()
                && !YearMonth.from(departureDateFrom).equals(departureMonth)) {
            throw new IllegalArgumentException("departureMonth must match the month of departureDateFrom");
        }

        if (!tripType.isRoundTrip()) {
            if (req.returnDateFrom() != null || req.returnDateTo() != null || req.minStayDays() != null || req.maxStayDays() != null) {
                throw new IllegalArgumentException("one-way routes cannot include return windows or stay constraints");
            }

            return new ResolvedTripWatch(
                    tripType, departureMonth,
                    departureDateFrom, departureDateTo,
                    null, null, null, null,
                    req.maxTransfers()
            );
        }

        if (req.returnDateFrom() == null || req.returnDateTo() == null) {
            throw new IllegalArgumentException("round-trip routes require returnDateFrom and returnDateTo");
        }
        if (req.returnDateFrom().isAfter(req.returnDateTo())) {
            throw new IllegalArgumentException("returnDateFrom must be on or before returnDateTo");
        }
        if (req.returnDateTo().isBefore(departureDateFrom)) {
            throw new IllegalArgumentException("returnDateTo must not be before departureDateFrom");
        }

        Integer minStayDays = req.minStayDays();
        Integer maxStayDays = req.maxStayDays();
        if ((minStayDays == null) != (maxStayDays == null)) {
            throw new IllegalArgumentException("minStayDays and maxStayDays must be provided together");
        }
        if (minStayDays != null && minStayDays.compareTo(maxStayDays) > 0) {
            throw new IllegalArgumentException("minStayDays must be less than or equal to maxStayDays");
        }
        if (!hasValidTripCombination(departureDateFrom, departureDateTo, req.returnDateFrom(), req.returnDateTo(), minStayDays, maxStayDays)) {
            throw new IllegalArgumentException("trip windows and stay constraints do not overlap");
        }

        return new ResolvedTripWatch(
                tripType, departureMonth,
                departureDateFrom, departureDateTo,
                req.returnDateFrom(), req.returnDateTo(),
                minStayDays, maxStayDays,
                req.maxTransfers()
        );
    }

    private RouteTripType resolveTripType(CreateRouteRequest req) {
        if (req.tripType() != null) {
            return req.tripType();
        }

        return req.returnDateFrom() != null
                || req.returnDateTo() != null
                || req.minStayDays() != null
                || req.maxStayDays() != null
                ? RouteTripType.ROUND_TRIP
                : RouteTripType.ONE_WAY;
    }

    private YearMonth resolveDepartureMonth(
            String requestedDepartureMonth,
            LocalDate requestedDepartureDateFrom,
            LocalDate requestedDepartureDateTo
    ) {
        if (requestedDepartureMonth != null && !requestedDepartureMonth.isBlank()) {
            try {
                return YearMonth.parse(requestedDepartureMonth);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("departureMonth must use YYYY-MM", ex);
            }
        }

        if (requestedDepartureDateFrom != null) {
            return YearMonth.from(requestedDepartureDateFrom);
        }

        if (requestedDepartureDateTo != null) {
            return YearMonth.from(requestedDepartureDateTo);
        }

        return YearMonth.now(ZoneOffset.UTC).plusMonths(defaultDepartureMonthOffset);
    }

    private boolean hasValidTripCombination(
            LocalDate departureDateFrom,
            LocalDate departureDateTo,
            LocalDate returnDateFrom,
            LocalDate returnDateTo,
            Integer minStayDays,
            Integer maxStayDays
    ) {
        for (LocalDate departure = departureDateFrom; !departure.isAfter(departureDateTo); departure = departure.plusDays(1)) {
            LocalDate earliestReturn = minStayDays == null ? departure : departure.plusDays(minStayDays - 1L);
            LocalDate latestReturn = maxStayDays == null ? returnDateTo : departure.plusDays(maxStayDays - 1L);

            if (!latestReturn.isBefore(returnDateFrom) && !earliestReturn.isAfter(returnDateTo)) {
                return true;
            }
        }

        return false;
    }

    private Route loadRoute(UUID routeId) {
        return repo.findById(routeId)
                .orElseThrow(() -> new NoSuchElementException("Route not found"));
    }

    private record ResolvedTripWatch(
            RouteTripType tripType,
            YearMonth departureMonth,
            LocalDate departureDateFrom,
            LocalDate departureDateTo,
            LocalDate returnDateFrom,
            LocalDate returnDateTo,
            Integer minStayDays,
            Integer maxStayDays,
            Integer maxTransfers
    ) {}
}
