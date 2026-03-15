package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class TravelpayoutsDataClientTest {

    private static final String SUCCESS_RESPONSE = """
            {"data":[{"flight_number":"8230","link":"/search/TLV2404LON1","departure_at":"2026-04-24T15:30:00+03:00","airline":"W9","price":65,"transfers":0},{"flight_number":"8231","link":"/search/TLV2604LON1","departure_at":"2026-04-26T07:20:00+03:00","airline":"W9","price":59,"transfers":1}],"currency":"usd","success":true}
            """;

    @Test
    void fetchMonthlyMarketSnapshotMapsOffersAndPreservesRawJson() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.ACCEPT_ENCODING, "gzip, deflate"))
                .andExpect(queryParam("origin", "TLV"))
                .andExpect(queryParam("destination", "LON"))
                .andExpect(queryParam("departure_at", "2026-04"))
                .andExpect(queryParam("currency", "usd"))
                .andExpect(queryParam("trip_class", "0"))
                .andExpect(queryParam("market", "us"))
                .andExpect(queryParam("token", "test-token"))
                .andRespond(withSuccess(SUCCESS_RESPONSE, MediaType.APPLICATION_JSON));

        TravelpayoutsMarketSnapshot snapshot = fixture.client.fetchMonthlyMarketSnapshot(
                new TravelpayoutsMonthlyFareQuery("tlv", "lon", "usd", "economy", YearMonth.of(2026, 4), null)
        );

        fixture.server.verify();
        assertThat(snapshot.provider()).isEqualTo("travelpayouts");
        assertThat(snapshot.departureMonth()).isEqualTo(YearMonth.of(2026, 4));
        assertThat(snapshot.bestKnownFare()).hasToString("59");
        assertThat(snapshot.offers()).hasSize(2);
        assertThat(snapshot.offers().getFirst().currency()).isEqualTo("USD");
        assertThat(snapshot.offers().getFirst().airline()).isEqualTo("W9");
        assertThat(snapshot.rawJson()).isEqualTo(SUCCESS_RESPONSE);
        assertThat(snapshot.cached()).isTrue();
    }

    @Test
    void fetchMonthlyMarketSnapshotHandlesEmptyData() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andRespond(withSuccess("{\"data\":[],\"currency\":\"usd\",\"success\":true}", MediaType.APPLICATION_JSON));

        TravelpayoutsMarketSnapshot snapshot = fixture.client.fetchMonthlyMarketSnapshot(
                new TravelpayoutsMonthlyFareQuery("TLV", "LON", "USD", "ECONOMY", YearMonth.of(2026, 4), null)
        );

        fixture.server.verify();
        assertThat(snapshot.offers()).isEmpty();
        assertThat(snapshot.bestKnownFare()).isNull();
    }

    @Test
    void fetchMonthlyMarketSnapshotRejectsMalformedResponses() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andRespond(withSuccess("{\"data\":\"oops\",\"success\":true}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> fixture.client.fetchMonthlyMarketSnapshot(
                new TravelpayoutsMonthlyFareQuery("TLV", "LON", "USD", "ECONOMY", YearMonth.of(2026, 4), null)
        )).isInstanceOf(TravelpayoutsResponseException.class)
                .hasMessageContaining("data");
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503})
    void fetchMonthlyMarketSnapshotTreatsRateLimitAndServerErrorsAsRetryable(int statusCode) {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andRespond(withStatus(HttpStatus.valueOf(statusCode))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"retry later\"}"));

        assertThatThrownBy(() -> fixture.client.fetchMonthlyMarketSnapshot(
                new TravelpayoutsMonthlyFareQuery("TLV", "LON", "USD", "ECONOMY", YearMonth.of(2026, 4), null)
        )).isInstanceOf(TravelpayoutsRetryableException.class)
                .hasMessageContaining("HTTP " + statusCode);
    }

    private static TestFixture newFixture(TravelpayoutsProperties properties) {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(properties.getBaseUrl())
                .defaultHeader(HttpHeaders.ACCEPT_ENCODING, "gzip, deflate");

        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        return new TestFixture(
                new TravelpayoutsDataClient(builder.build(), new ObjectMapper(), properties),
                server
        );
    }

    private static TravelpayoutsProperties enabledProperties() {
        TravelpayoutsProperties properties = new TravelpayoutsProperties();
        properties.setEnabled(true);
        properties.setToken("test-token");
        properties.setMarket("us");
        properties.setConnectTimeout(Duration.ofSeconds(2));
        properties.setReadTimeout(Duration.ofSeconds(5));
        return properties;
    }

    private record TestFixture(TravelpayoutsDataClient client, MockRestServiceServer server) {
    }
}
