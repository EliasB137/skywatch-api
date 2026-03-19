package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.pricing.dto.LatestPriceResponse;
import org.skywatch.skywatchapi.pricing.dto.PriceHistoryEntryResponse;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteTripType;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class PriceResponseFactoryTest {

    private final PriceResponseFactory factory = new PriceResponseFactory(JsonMapper.builder().build());

    @Test
    void historyEntryFlattensTravelpayoutsOffersAndAppliesRoundTripConstraints() {
        Route route = Route.create(
                "TLV",
                "PAR",
                "ECONOMY",
                "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 4, 20),
                LocalDate.of(2026, 4, 14),
                LocalDate.of(2026, 4, 24),
                3,
                4,
                1
        );
        PriceSnapshot snapshot = PriceSnapshot.of(
                route.getId(),
                "travelpayouts",
                new BigDecimal("106.00"),
                "USD",
                Instant.parse("2026-03-16T15:24:28Z"),
                """
                {
                  "data": [
                    {
                      "price": 98,
                      "airline": "W4",
                      "origin_airport": "TLV",
                      "destination_airport": "ORY",
                      "duration_to": 345,
                      "duration_back": 500,
                      "transfers": 2,
                      "return_transfers": 0,
                      "departure_at": "2026-04-12T11:15:00+03:00",
                      "return_at": "2026-04-15T20:15:00+02:00",
                      "link": "/search/offer-098"
                    },
                    {
                      "price": 106,
                      "airline": "W4",
                      "origin_airport": "TLV",
                      "destination_airport": "ORY",
                      "duration_to": 345,
                      "duration_back": 500,
                      "transfers": 1,
                      "return_transfers": 1,
                      "departure_at": "2026-04-13T11:15:00+03:00",
                      "return_at": "2026-04-15T20:15:00+02:00",
                      "expires_at": "2026-03-16T17:24:28Z",
                      "link": "/search/offer-106"
                    },
                    {
                      "price": 117,
                      "airline": "W4",
                      "transfers": 1,
                      "return_transfers": 1,
                      "departure_at": "2026-04-18T18:55:00+03:00",
                      "return_at": "2026-04-24T18:55:00+02:00",
                      "link": "/search/offer-117"
                    }
                  ],
                  "currency": "usd",
                  "success": true
                }
                """
        );

        PriceHistoryEntryResponse response = factory.toHistoryEntry(route, snapshot, false);

        assertThat(response.tripType()).isEqualTo(RouteTripType.ROUND_TRIP);
        assertThat(response.monitoredDepartureMonth()).isEqualTo("2026-04");
        assertThat(response.departureDateFrom()).isEqualTo(LocalDate.of(2026, 4, 10));
        assertThat(response.departureDateTo()).isEqualTo(LocalDate.of(2026, 4, 20));
        assertThat(response.returnDateFrom()).isEqualTo(LocalDate.of(2026, 4, 14));
        assertThat(response.returnDateTo()).isEqualTo(LocalDate.of(2026, 4, 24));
        assertThat(response.minStayDays()).isEqualTo(3);
        assertThat(response.maxStayDays()).isEqualTo(4);
        assertThat(response.maxTransfers()).isEqualTo(1);
        assertThat(response.bestKnownFare()).isEqualByComparingTo("106.00");
        assertThat(response.offerCount()).isEqualTo(1);
        assertThat(response.topOffers()).hasSize(1);
        assertThat(response.topOffers().getFirst().price()).isEqualByComparingTo("106");
        assertThat(response.topOffers().getFirst().airline()).isEqualTo("W4");
        assertThat(response.topOffers().getFirst().originAirport()).isEqualTo("TLV");
        assertThat(response.topOffers().getFirst().destinationAirport()).isEqualTo("ORY");
        assertThat(response.topOffers().getFirst().outboundDurationMinutes()).isEqualTo(345);
        assertThat(response.topOffers().getFirst().returnDurationMinutes()).isEqualTo(500);
        assertThat(response.topOffers().getFirst().returnTransfers()).isEqualTo(1);
        assertThat(response.topOffers().getFirst().stayDays()).isEqualTo(3);
        assertThat(response.topOffers().getFirst().expiresAt()).isEqualTo(Instant.parse("2026-03-16T17:24:28Z"));
        assertThat(response.topOffers().getFirst().providerLinkPath()).isEqualTo("/search/offer-106");
        assertThat(response.topOffers().getFirst().bookingUrl()).isEqualTo("https://www.aviasales.com/search/offer-106");
        assertThat(response.raw()).isNull();
    }

    @Test
    void latestResponseUnderstandsLegacyCacheShape() {
        Route route = Route.create("TLV", "LON", "ECONOMY", "USD", YearMonth.of(2026, 4));

        LatestPriceResponse response = factory.fromCached(
                route,
                """
                {
                  "routeId": "%s",
                  "departureMonth": "2026-04",
                  "amount": "199.99",
                  "currency": "USD",
                  "observedAt": "2026-03-15T10:15:30Z"
                }
                """.formatted(route.getId())
        );

        assertThat(response.routeId()).isEqualTo(route.getId());
        assertThat(response.tripType()).isEqualTo(RouteTripType.ONE_WAY);
        assertThat(response.monitoredDepartureMonth()).isEqualTo("2026-04");
        assertThat(response.departureDateFrom()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(response.departureDateTo()).isEqualTo(LocalDate.of(2026, 4, 30));
        assertThat(response.returnDateFrom()).isNull();
        assertThat(response.returnDateTo()).isNull();
        assertThat(response.minStayDays()).isNull();
        assertThat(response.maxStayDays()).isNull();
        assertThat(response.maxTransfers()).isNull();
        assertThat(response.bestKnownFare()).isEqualByComparingTo("199.99");
        assertThat(response.currency()).isEqualTo("USD");
        assertThat(response.observedAt()).isEqualTo(Instant.parse("2026-03-15T10:15:30Z"));
    }
}
