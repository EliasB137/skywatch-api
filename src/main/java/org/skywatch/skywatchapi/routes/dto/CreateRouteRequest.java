package org.skywatch.skywatchapi.routes.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.skywatch.skywatchapi.routes.RouteTripType;

import java.time.LocalDate;

public record CreateRouteRequest(
        @NotBlank @Size(min = 3, max = 3) String origin,
        @NotBlank @Size(min = 3, max = 3) String destination,
        @NotBlank String cabinClass,
        @NotBlank @Size(min = 3, max = 3) String currency,
        RouteTripType tripType,
        @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "departureMonth must use YYYY-MM") String departureMonth,
        LocalDate departureDateFrom,
        LocalDate departureDateTo,
        LocalDate returnDateFrom,
        LocalDate returnDateTo,
        @Positive Integer minStayDays,
        @Positive Integer maxStayDays,
        @PositiveOrZero Integer maxTransfers
) {}

/**
 * A 'record' is a special type of Java class used for "Data Carriers."
 * * 1. It is IMMUTABLE: Once created, the data cannot be changed (no setters).
 * 2. NO BOILERPLATE: Java automatically creates the constructor,
 * equals(), hashCode(), and toString() methods for you.
 * 3. NO 'GET' PREFIX: To get the origin, you call .origin() instead of .getOrigin().
 */

// this is where the user interacts with the controller
// spring does all the checks with the annotations seen above
// so the dto is concerned with validation and presentation
