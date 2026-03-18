package org.skywatch.skywatchapi.routes;

import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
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
        ResolvedTripWindow tripWindow = resolveTripWindow(
                req.departureMonth(),
                req.departureDateFrom(),
                req.departureDateTo()
        );

        if (origin.equals(destination)) {
            throw new IllegalArgumentException("origin and destination must differ");
        }

        Route route = Route.create(
                origin,
                destination,
                cabin,
                currency,
                tripWindow.departureMonth(),
                tripWindow.departureDateFrom(),
                tripWindow.departureDateTo(),
                req.maxTransfers()
        );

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

    private ResolvedTripWindow resolveTripWindow(
            String requestedDepartureMonth,
            LocalDate requestedDepartureDateFrom,
            LocalDate requestedDepartureDateTo
    ) {
        YearMonth departureMonth = resolveDepartureMonth(
                requestedDepartureMonth,
                requestedDepartureDateFrom,
                requestedDepartureDateTo
        );
        LocalDate departureDateFrom = requestedDepartureDateFrom != null
                ? requestedDepartureDateFrom
                : departureMonth.atDay(1);
        LocalDate departureDateTo = requestedDepartureDateTo != null
                ? requestedDepartureDateTo
                : departureMonth.atEndOfMonth();

        if (departureDateFrom.isAfter(departureDateTo)) {
            throw new IllegalArgumentException("departureDateFrom must be on or before departureDateTo");
        }

        if (!YearMonth.from(departureDateFrom).equals(departureMonth)
                || !YearMonth.from(departureDateTo).equals(departureMonth)) {
            throw new IllegalArgumentException("departureDateFrom and departureDateTo must stay within departureMonth");
        }

        return new ResolvedTripWindow(departureMonth, departureDateFrom, departureDateTo);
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

    private record ResolvedTripWindow(
            YearMonth departureMonth,
            LocalDate departureDateFrom,
            LocalDate departureDateTo
    ) {}
}


// the transactional annotation insures that all actions after that happen after all succeed or all fail
// the service checks weather the data is okay before saving it
