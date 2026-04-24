package org.skywatch.skywatchapi.routes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RouteRepository extends JpaRepository<Route, UUID> {

    Optional<Route> findByOriginAndDestinationAndCabinClassAndCurrencyAndTripTypeAndDepartureDateFromAndDepartureDateToAndReturnDateFromAndReturnDateToAndMinStayDaysAndMaxStayDaysAndMaxTransfersAndCreatedBy(
            String origin,
            String destination,
            String cabinClass,
            String currency,
            RouteTripType tripType,
            LocalDate departureDateFrom,
            LocalDate departureDateTo,
            LocalDate returnDateFrom,
            LocalDate returnDateTo,
            Integer minStayDays,
            Integer maxStayDays,
            Integer maxTransfers,
            UUID createdBy
    );

    List<Route> findByActive(boolean active);

    Page<Route> findByCreatedBy(UUID createdBy, Pageable pageable);

    Page<Route> findByActiveAndCreatedBy(boolean active, UUID createdBy, Pageable pageable);
}

// Optional is used as a protective safety method which prevents a NULLPOINTEREXEPTION
// so instead of checking if(route==null) we can use more cleaner code like
// routeRepo.findBy().orElseThrow()

// sql query
//SELECT * FROM routes
//WHERE origin = ?
//AND destination = ?
//AND cabin_class = ?
//AND currency = ?;

// findBy = SELECT
// Origin = it looks at the Route entity find the field named origin and adds WHERE = origin =?
// And = adds the SQL AND operator
// destination = it finds the field destination and adds destination = ? to the query


