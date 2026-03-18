package org.skywatch.skywatchapi.routes.dto;

import org.skywatch.skywatchapi.routes.RouteTripType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record RouteResponse(
        UUID id,
        String origin,
        String destination,
        String cabinClass,
        String currency,
        RouteTripType tripType,
        String departureMonth,
        LocalDate departureDateFrom,
        LocalDate departureDateTo,
        LocalDate returnDateFrom,
        LocalDate returnDateTo,
        Integer minStayDays,
        Integer maxStayDays,
        Integer maxTransfers,
        boolean active,
        Instant createdAt // this is used instead of date
) {}


// this completes the lifecycle DTO -> entity -> dto
// request dto = user wants to fly from jfk to telaviv
// entity the service create the official record and gives it a uuid sets activeto true
// response = the api sedns back the confirmation with all the details and the timesamp
