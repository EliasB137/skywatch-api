package org.skywatch.skywatchapi.routes;

import jakarta.validation.Valid;
import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.skywatch.skywatchapi.routes.dto.RouteResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/routes")
public class RouteController {

    private final RouteService service;

    public RouteController(RouteService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RouteResponse create(@RequestBody @Valid CreateRouteRequest req) {
        Route r = service.create(req);
        return toResponse(r);
    }

    @GetMapping
    public List<RouteResponse> list() {
        return service.list().stream().map(this::toResponse).toList();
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


// the response status annotation return 201 created instead of 200 ok to make the api easier to debug
// the valid annotation enforces the previous annotations that we writen inside the createRouteRequest and won't even run the method

// lets breakdown service.list().stream().map(this::toResponse).toList();
// service.list() = the source that goes to the database and brings back a List<Route>.(box full of ingredients)
// .stream() = opens the box full of ingredients onto a moving conveyer belt so that we could deal with each route as it passes
// .map(this::toResponse) = Transformation station
// map = mean s tot transform every item on the belt into something else
// this::toResponse is a method reference  for every route passing by grab it and run it through the toResponse method
// at the end of the above station we no longer have Rote entities on the belt we have RouteResponse records
// .toList() = this is the packaging station it grabs all the finished RouteResponse object off the conveyor belt and puts them into a new list
