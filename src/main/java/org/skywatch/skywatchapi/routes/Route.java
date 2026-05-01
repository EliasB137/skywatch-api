package org.skywatch.skywatchapi.routes;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.UUID;



@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)// generate the protected constructor using lombok
@Table(
        name = "routes",
        uniqueConstraints = @UniqueConstraint(
        name = "uq_route",
                columnNames = {
                        "origin", "destination", "cabin_class", "currency", "trip_type",
                        "departure_date_from", "departure_date_to",
                        "return_date_from", "return_date_to",
                        "min_stay_days", "max_stay_days",
                        "max_transfers", "created_by"
                }
        )
)

public class Route {

    @Id
    @Column(nullable = false)
    private UUID id;

    @Column(nullable = false, length = 3)
    private String origin;

    @Column(nullable = false, length = 3)
    private String destination;

    @Column(name = "cabin_class", nullable = false)
    private String cabinClass;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "trip_type", nullable = false, length = 20)
    private RouteTripType tripType;

    @Column(name = "departure_month", nullable = false, length = 7)
    private YearMonth departureMonth;

    @Column(name = "departure_date_from", nullable = false)
    private LocalDate departureDateFrom;

    @Column(name = "departure_date_to", nullable = false)
    private LocalDate departureDateTo;

    @Column(name = "return_date_from")
    private LocalDate returnDateFrom;

    @Column(name = "return_date_to")
    private LocalDate returnDateTo;

    @Column(name = "min_stay_days")
    private Integer minStayDays;

    @Column(name = "max_stay_days")
    private Integer maxStayDays;

    @Column(name = "max_transfers")
    private Integer maxTransfers;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by")
    private UUID createdBy;


    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
        origin = origin == null ? null : origin.toUpperCase();
        destination = destination == null ? null : destination.toUpperCase();
        currency = currency == null ? null : currency.toUpperCase();
        if (cabinClass == null) cabinClass = "ECONOMY";
        if (tripType == null) tripType = RouteTripType.ONE_WAY;
    }


    // Factory for clean creation
    // This function is used for clearner more readable code
    // Route r = Route.create("JFK", "LAX", "ECONOMY", "USD");
    // sets to active automatically
    public static Route create(String origin, String destination, String cabinClass, String currency, YearMonth departureMonth) {
        return create(
                origin,
                destination,
                cabinClass,
                currency,
                RouteTripType.ONE_WAY,
                departureMonth,
                departureMonth.atDay(1),
                departureMonth.atEndOfMonth(),
                null,
                null,
                null,
                null,
                null
        );
    }

    public static Route create(
            String origin,
            String destination,
            String cabinClass,
            String currency,
            RouteTripType tripType,
            YearMonth departureMonth,
            LocalDate departureDateFrom,
            LocalDate departureDateTo,
            LocalDate returnDateFrom,
            LocalDate returnDateTo,
            Integer minStayDays,
            Integer maxStayDays,
            Integer maxTransfers
    ) {
        Route r = new Route();
        r.origin = origin;
        r.destination = destination;
        r.cabinClass = cabinClass;
        r.currency = currency;
        r.tripType = tripType;
        r.departureMonth = departureMonth;
        r.departureDateFrom = departureDateFrom;
        r.departureDateTo = departureDateTo;
        r.returnDateFrom = returnDateFrom;
        r.returnDateTo = returnDateTo;
        r.minStayDays = minStayDays;
        r.maxStayDays = maxStayDays;
        r.maxTransfers = maxTransfers;
        r.active = true;
        return r;
    }

    public boolean matchesOffer(
            OffsetDateTime departureAt,
            OffsetDateTime returnAt,
            Integer outboundTransfers,
            Integer returnTransfers
    ) {
        if (departureAt == null) {
            return false;
        }

        if (!matchesDepartureDate(departureAt.toLocalDate())) {
            return false;
        }

        if (!tripType.isRoundTrip()) {
            return matchesTransfers(outboundTransfers, null);
        }

        if (!matchesReturnDate(returnAt == null ? null : returnAt.toLocalDate())) {
            return false;
        }

        return matchesStayDays(departureAt.toLocalDate(), returnAt.toLocalDate())
                && matchesTransfers(outboundTransfers, returnTransfers);
    }

    public boolean matchesDepartureDate(LocalDate departureDate) {
        if (departureDate == null) {
            return false;
        }

        return !departureDate.isBefore(departureDateFrom) && !departureDate.isAfter(departureDateTo);
    }

    public boolean matchesTransfers(Integer transfers) {
        return matchesTransfers(transfers, null);
    }

    public boolean matchesTransfers(Integer outboundTransfers, Integer returnTransfers) {
        if (maxTransfers == null) {
            return true;
        }

        if (outboundTransfers == null || outboundTransfers > maxTransfers) {
            return false;
        }

        return !tripType.isRoundTrip() || (returnTransfers == null || returnTransfers <= maxTransfers);
    }

    public boolean matchesReturnDate(LocalDate returnDate) {
        if (!tripType.isRoundTrip()) {
            return returnDate == null;
        }
        if (returnDate == null || returnDateFrom == null || returnDateTo == null) {
            return false;
        }

        return !returnDate.isBefore(returnDateFrom) && !returnDate.isAfter(returnDateTo);
    }

    public boolean matchesStayDays(LocalDate departureDate, LocalDate returnDate) {
        if (!tripType.isRoundTrip()) {
            return returnDate == null;
        }
        if (departureDate == null || returnDate == null || returnDate.isBefore(departureDate)) {
            return false;
        }

        int stayDays = Math.toIntExact(ChronoUnit.DAYS.between(departureDate, returnDate) + 1);
        if (minStayDays != null && stayDays < minStayDays) {
            return false;
        }
        if (maxStayDays != null && stayDays > maxStayDays) {
            return false;
        }

        return true;
    }

    public boolean isRoundTrip() {
        return tripType != null && tripType.isRoundTrip();
    }

    public void setCreatedBy(UUID createdBy) {
        this.createdBy = createdBy;
    }

    public void pause() {
        active = false;
    }

    public void resume() {
        active = true;
    }
}


// some comments to keep in mind some variables use the camel case that is why they need to be manually mapped
// @PrePersist is a life cycle hook ... does a quick check and fix before a certain route is saved to the database
