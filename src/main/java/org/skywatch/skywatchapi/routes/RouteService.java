package org.skywatch.skywatchapi.routes;

import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
public class RouteService {

    private final RouteRepository repo;
    private final int defaultDepartureMonthOffset;

    public RouteService(
            RouteRepository repo,
            @Value("${skywatch.pricing.departure-month-offset:1}") int defaultDepartureMonthOffset
    ) {
        this.repo = repo;
        this.defaultDepartureMonthOffset = defaultDepartureMonthOffset;
    }

    @Transactional
    public Route create(CreateRouteRequest req) {
        String origin = req.origin().toUpperCase();// normalization
        String destination = req.destination().toUpperCase();
        String cabin = req.cabinClass().toUpperCase();
        String currency = req.currency().toUpperCase();
        YearMonth departureMonth = resolveDepartureMonth(req.departureMonth());

        if (origin.equals(destination)) {
            throw new IllegalArgumentException("origin and destination must differ");
        }

        Route route = Route.create(origin, destination, cabin, currency, departureMonth);

        try {
            return repo.save(route);
        } catch (DataIntegrityViolationException e) {
            // Unique constraint hit
            throw new IllegalStateException("route already exists");
        }
    }

    @Transactional(readOnly = true)
    public List<Route> list() {
        return repo.findAll();
    }

    private YearMonth resolveDepartureMonth(String requestedDepartureMonth) {
        if (requestedDepartureMonth == null || requestedDepartureMonth.isBlank()) {
            return YearMonth.now(ZoneOffset.UTC).plusMonths(defaultDepartureMonthOffset);
        }
        try {
            return YearMonth.parse(requestedDepartureMonth);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("departureMonth must use YYYY-MM", ex);
        }
    }
}


// the transactional annotation insures that all actions after that happen after all succeed or all fail
// the service checks weather the data is okay before saving it
