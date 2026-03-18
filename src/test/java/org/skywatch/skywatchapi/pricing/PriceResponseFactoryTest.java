package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.pricing.dto.LatestPriceResponse;
import org.skywatch.skywatchapi.pricing.dto.PriceHistoryEntryResponse;
import org.skywatch.skywatchapi.routes.Route;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class PriceResponseFactoryTest {

    private final PriceResponseFactory factory = new PriceResponseFactory(JsonMapper.builder().build());

    @Test
    void historyEntryFlattensTravelpayoutsOffersAndOmitsRawByDefault() {
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 4));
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
                      "price": 106,
                      "airline": "W4",
                      "gate": "Trip.com",
                      "origin_airport": "TLV",
                      "destination_airport": "ORY",
                      "duration": 845,
                      "transfers": 1,
                      "departure_at": "2026-04-13T11:15:00+03:00",
                      "expires_at": "2026-03-16T17:24:28Z",
                      "link": "/search/offer-106"
                    },
                    {
                      "price": 117,
                      "airline": "W4",
                      "transfers": 1,
                      "departure_at": "2026-04-27T18:55:00+03:00",
                      "link": "/search/offer-117"
                    }
                  ],
                  "currency": "usd",
                  "success": true
                }
                """
        );

        PriceHistoryEntryResponse response = factory.toHistoryEntry(route, snapshot, false);

        assertThat(response.monitoredDepartureMonth()).isEqualTo("2026-04");
        assertThat(response.bestKnownFare()).isEqualByComparingTo("106.00");
        assertThat(response.offerCount()).isEqualTo(2);
        assertThat(response.topOffers()).hasSize(2);
        assertThat(response.topOffers().getFirst().price()).isEqualByComparingTo("106");
        assertThat(response.topOffers().getFirst().airline()).isEqualTo("W4");
        assertThat(response.topOffers().getFirst().gate()).isEqualTo("Trip.com");
        assertThat(response.topOffers().getFirst().originAirport()).isEqualTo("TLV");
        assertThat(response.topOffers().getFirst().destinationAirport()).isEqualTo("ORY");
        assertThat(response.topOffers().getFirst().durationMinutes()).isEqualTo(845);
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
                  "amount": "199.99",
                  "currency": "USD",
                  "observedAt": "2026-03-15T10:15:30Z"
                }
                """.formatted(route.getId())
        );

        assertThat(response.routeId()).isEqualTo(route.getId());
        assertThat(response.monitoredDepartureMonth()).isEqualTo("2026-04");
        assertThat(response.bestKnownFare()).isEqualByComparingTo("199.99");
        assertThat(response.currency()).isEqualTo("USD");
        assertThat(response.observedAt()).isEqualTo(Instant.parse("2026-03-15T10:15:30Z"));
    }
}
