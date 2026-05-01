package org.skywatch.skywatchapi.routes;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class RouteMatchingTest {

    @Test
    void matchesTransfersAcceptsAnythingWhenMaxTransfersIsNull() {
        Route route = roundTripRoute(null);
        assertThat(route.matchesTransfers(5, 5)).isTrue();
        assertThat(route.matchesTransfers(null, null)).isTrue();
    }

    @Test
    void matchesTransfersRejectsOfferWhenOutboundExceedsLimit() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesTransfers(2, 0)).isFalse();
    }

    @Test
    void matchesTransfersRejectsOfferWhenOutboundIsNull() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesTransfers(null, 0)).isFalse();
    }

    @Test
    void matchesTransfersRejectsOfferWhenReturnExceedsLimit() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesTransfers(0, 2)).isFalse();
    }

    @Test
    void matchesTransfersAcceptsRoundTripOfferWhenReturnTransfersIsNull() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesTransfers(0, null)).isTrue();
    }

    @Test
    void matchesTransfersAcceptsOfferWhenBothLegsAreWithinLimit() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesTransfers(1, 1)).isTrue();
        assertThat(route.matchesTransfers(0, 0)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0, true",
            "1, 0, true",
            "0, 1, true",
            "1, 1, true",
            "0, 99, true",
            "2, 0, false",
    })
    void matchesTransfersOneWayIgnoresReturnTransfers(int outbound, int returnTransfers, boolean expected) {
        Route route = oneWayRoute(1);
        assertThat(route.matchesTransfers(outbound, returnTransfers)).isEqualTo(expected);
    }

    @Test
    void matchesOfferAcceptsRoundTripOfferWithNullReturnTransfers() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesOffer(
                OffsetDateTime.parse("2026-04-12T10:00:00Z"),
                OffsetDateTime.parse("2026-04-15T10:00:00Z"),
                0,
                null
        )).isTrue();
    }

    @Test
    void matchesOfferRejectsRoundTripOfferWhereReturnExceedsLimit() {
        Route route = roundTripRoute(1);
        assertThat(route.matchesOffer(
                OffsetDateTime.parse("2026-04-12T10:00:00Z"),
                OffsetDateTime.parse("2026-04-15T10:00:00Z"),
                0,
                2
        )).isFalse();
    }

    @Test
    void matchesOfferRejectsOfferWithNullDepartureDate() {
        Route route = oneWayRoute(null);
        assertThat(route.matchesOffer(null, null, 0, null)).isFalse();
    }

    private static Route roundTripRoute(Integer maxTransfers) {
        return Route.create(
                "TLV", "PAR", "ECONOMY", "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 15),
                LocalDate.of(2026, 4, 14), LocalDate.of(2026, 4, 20),
                3, 7,
                maxTransfers
        );
    }

    private static Route oneWayRoute(Integer maxTransfers) {
        return Route.create(
                "TLV", "LON", "ECONOMY", "USD",
                RouteTripType.ONE_WAY,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 20),
                null, null, null, null,
                maxTransfers
        );
    }
}
