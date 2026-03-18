package org.skywatch.skywatchapi.routes;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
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
                columnNames = {"origin", "destination", "cabin_class", "currency", "departure_date_from", "departure_date_to"}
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

    @Column(name = "departure_month", nullable = false, length = 7)
    private YearMonth departureMonth;

    @Column(name = "departure_date_from", nullable = false)
    private LocalDate departureDateFrom;

    @Column(name = "departure_date_to", nullable = false)
    private LocalDate departureDateTo;

    @Column(name = "max_transfers")
    private Integer maxTransfers;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;


    @PrePersist
    void prePersist() {
        if (id == null) id = UUID.randomUUID();
        if (createdAt == null) createdAt = Instant.now();
        origin = origin == null ? null : origin.toUpperCase();
        destination = destination == null ? null : destination.toUpperCase();
        currency = currency == null ? null : currency.toUpperCase();
        if (cabinClass == null) cabinClass = "ECONOMY";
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
                departureMonth,
                departureMonth.atDay(1),
                departureMonth.atEndOfMonth(),
                null
        );
    }

    public static Route create(
            String origin,
            String destination,
            String cabinClass,
            String currency,
            YearMonth departureMonth,
            LocalDate departureDateFrom,
            LocalDate departureDateTo,
            Integer maxTransfers
    ) {
        Route r = new Route();
        r.origin = origin;
        r.destination = destination;
        r.cabinClass = cabinClass;
        r.currency = currency;
        r.departureMonth = departureMonth;
        r.departureDateFrom = departureDateFrom;
        r.departureDateTo = departureDateTo;
        r.maxTransfers = maxTransfers;
        r.active = true;
        return r;
    }

    public boolean matchesOffer(OffsetDateTime departureAt, Integer transfers) {
        if (departureAt == null) {
            return false;
        }

        return matchesDepartureDate(departureAt.toLocalDate()) && matchesTransfers(transfers);
    }

    public boolean matchesDepartureDate(LocalDate departureDate) {
        if (departureDate == null) {
            return false;
        }

        return !departureDate.isBefore(departureDateFrom) && !departureDate.isAfter(departureDateTo);
    }

    public boolean matchesTransfers(Integer transfers) {
        if (maxTransfers == null) {
            return true;
        }

        return transfers != null && transfers <= maxTransfers;
    }
}


// some comments to keep in mind some variables use the camel case that is why they need to be manually mapped
// @PrePersist is a life cycle hook ... does a quick check and fix before a certain route is saved to the database
