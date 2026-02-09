package org.skywatch.skywatchapi.routes;

import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class RouteService {

    private final RouteRepository repo;

    public RouteService(RouteRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public Route create(CreateRouteRequest req) {
        String origin = req.origin().toUpperCase();// normalization
        String destination = req.destination().toUpperCase();
        String cabin = req.cabinClass().toUpperCase();
        String currency = req.currency().toUpperCase();

        if (origin.equals(destination)) {
            throw new IllegalArgumentException("origin and destination must differ");
        }

        Route route = Route.create(origin, destination, cabin, currency);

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
}


// the transactional annotation insures that all actions after that happen after all succeed or all fail
// the service checks weather the data is okay before saving it