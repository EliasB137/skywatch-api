package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;

import java.math.BigDecimal;
import java.time.Instant;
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

        TravelpayoutsMarketSnapshot source = new TravelpayoutsMarketSnapshot(
                "travelpayouts",
                Instant.parse("2026-03-15T10:15:30Z"),
                YearMonth.of(2026, 4),
                new BigDecimal("180.00"),
                List.of(new TravelpayoutsFareOffer(
                        new BigDecimal("180.00"),
                        "usd",
                        OffsetDateTime.parse("2026-04-12T06:45:00+01:00"),
                        null,
                        0,
                        "FR",
                        Instant.parse("2026-03-16T10:15:30Z"),
                        "/search/example"
                )),
                "{\"data\":[]}",
                true
        );
        when(client.fetchMonthlyMarketSnapshot(new TravelpayoutsMonthlyFareQuery("TLV", "LON", "USD", "ECONOMY", YearMonth.of(2026, 4), null)))
                .thenReturn(source);

        PriceProvider.MarketSnapshot snapshot = provider.fetchMarketSnapshot(
                new PriceProvider.PriceRequest(UUID.randomUUID(), "TLV", "LON", "ECONOMY", "USD", YearMonth.of(2026, 4))
        );

        assertThat(snapshot.bestKnownFare()).isEqualByComparingTo("180.00");
        assertThat(snapshot.currency()).isEqualTo("USD");
        assertThat(snapshot.offers()).hasSize(1);
        assertThat(snapshot.offers().getFirst().airline()).isEqualTo("FR");
        assertThat(snapshot.rawJson()).isEqualTo("{\"data\":[]}");
        assertThat(snapshot.cached()).isTrue();
    }
}
