package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.RouteTripType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TravelpayoutsPriceProviderTest {

    @Test
    void adaptsTravelpayoutsSnapshotToGenericProviderContract() {
        TravelpayoutsDataClient client = mock(TravelpayoutsDataClient.class);
        TravelpayoutsPriceProvider provider = new TravelpayoutsPriceProvider(client);

        PriceProvider.PriceRequest request = new PriceProvider.PriceRequest(
                UUID.randomUUID(),
                "TLV",
                "LON",
                "ECONOMY",
                "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 4, 12),
                LocalDate.of(2026, 4, 14),
                LocalDate.of(2026, 4, 18),
                3,
                5,
                1
        );

        TravelpayoutsMarketSnapshot source = new TravelpayoutsMarketSnapshot(
                "travelpayouts",
                Instant.parse("2026-03-15T10:15:30Z"),
                YearMonth.of(2026, 4),
                new BigDecimal("180.00"),
                List.of(new TravelpayoutsFareOffer(
                        new BigDecimal("180.00"),
                        "usd",
                        OffsetDateTime.parse("2026-04-12T06:45:00+01:00"),
                        OffsetDateTime.parse("2026-04-15T18:45:00+01:00"),
                        0,
                        1,
                        320,
                        340,
                        "FR",
                        Instant.parse("2026-03-16T10:15:30Z"),
                        "/search/example"
                )),
                "{\"data\":[]}",
                true
        );
        when(client.fetchMarketSnapshot(request)).thenReturn(source);

        PriceProvider.MarketSnapshot snapshot = provider.fetchMarketSnapshot(request);

        assertThat(snapshot.bestKnownFare()).isEqualByComparingTo("180.00");
        assertThat(snapshot.currency()).isEqualTo("USD");
        assertThat(snapshot.offers()).hasSize(1);
        assertThat(snapshot.offers().getFirst().airline()).isEqualTo("FR");
        assertThat(snapshot.offers().getFirst().returnAt()).isEqualTo(OffsetDateTime.parse("2026-04-15T18:45:00+01:00"));
        assertThat(snapshot.offers().getFirst().returnTransfers()).isEqualTo(1);
        assertThat(snapshot.offers().getFirst().outboundDurationMinutes()).isEqualTo(320);
        assertThat(snapshot.offers().getFirst().returnDurationMinutes()).isEqualTo(340);
        assertThat(snapshot.rawJson()).isEqualTo("{\"data\":[]}");
        assertThat(snapshot.cached()).isTrue();
    }
}
