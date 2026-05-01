package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.skywatch.skywatchapi.routes.RouteTripType;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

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

    private static final String ONE_WAY_RESPONSE = """
            {"data":[{"flight_number":"8230","link":"/search/TLV2404LON1","origin_airport":"TLV","destination_airport":"LGW","duration":320,"departure_at":"2026-04-24T15:30:00+03:00","airline":"W9","price":65,"transfers":0},{"flight_number":"8231","link":"/search/TLV2604LON1","origin_airport":"TLV","destination_airport":"LHR","duration":410,"departure_at":"2026-04-26T07:20:00+03:00","airline":"W9","price":59,"transfers":1}],"currency":"usd","success":true}
            """;

    private static final String ROUND_TRIP_RESPONSE = """
            {"data":[{"flight_number":"8230","link":"/search/TLV1204PAR1404","origin_airport":"TLV","destination_airport":"ORY","duration":660,"duration_to":320,"duration_back":340,"departure_at":"2026-04-12T15:30:00+03:00","return_at":"2026-04-14T20:10:00+02:00","airline":"W9","price":165,"transfers":0,"return_transfers":1}],"currency":"usd","success":true}
            """;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void fetchMarketSnapshotMapsOneWayOffersAndNormalizesRawJson() throws Exception {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.ACCEPT_ENCODING, "gzip, deflate"))
                .andExpect(queryParam("origin", "TLV"))
                .andExpect(queryParam("destination", "LON"))
                .andExpect(queryParam("departure_at", "2026-04"))
                .andExpect(queryParam("one_way", "true"))
                .andExpect(queryParam("currency", "usd"))
                .andExpect(queryParam("trip_class", "0"))
                .andExpect(queryParam("market", "us"))
                .andExpect(queryParam("token", "test-token"))
                .andRespond(withSuccess(ONE_WAY_RESPONSE, MediaType.APPLICATION_JSON));

        TravelpayoutsMarketSnapshot snapshot = fixture.client.fetchMarketSnapshot(oneWayRequest());

        fixture.server.verify();
        assertThat(snapshot.provider()).isEqualTo("travelpayouts");
        assertThat(snapshot.departureMonth()).isEqualTo(YearMonth.of(2026, 4));
        assertThat(snapshot.bestKnownFare()).hasToString("59");
        assertThat(snapshot.offers()).hasSize(2);
        assertThat(snapshot.offers().getFirst().currency()).isEqualTo("USD");
        assertThat(snapshot.offers().getFirst().airline()).isEqualTo("W9");
        assertThat(snapshot.offers().getFirst().returnDate()).isNull();

        JsonNode rawJson = objectMapper.readTree(snapshot.rawJson());
        assertThat(rawJson.path("currency").asText()).isEqualTo("usd");
        assertThat(rawJson.path("data")).hasSize(2);
        assertThat(rawJson.path("data").get(0).path("price").decimalValue()).isEqualByComparingTo("59");
    }

    @Test
    void fetchMarketSnapshotUsesExactDepartureDateForExactOneWayWatch() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("departure_at", "2026-04-24"))
                .andExpect(queryParam("one_way", "true"))
                .andRespond(withSuccess(ONE_WAY_RESPONSE, MediaType.APPLICATION_JSON));

        TravelpayoutsMarketSnapshot snapshot = fixture.client.fetchMarketSnapshot(exactOneWayRequest());

        fixture.server.verify();
        assertThat(snapshot.offers()).hasSize(2);
    }

    @Test
    void fetchMarketSnapshotBuildsRoundTripQueryAndPreservesReturnFields() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("departure_at", "2026-04"))
                .andExpect(queryParam("return_at", "2026-04"))
                .andExpect(queryParam("one_way", "false"))
                .andExpect(queryParam("trip_class", "0"))
                .andRespond(withSuccess(ROUND_TRIP_RESPONSE, MediaType.APPLICATION_JSON));

        TravelpayoutsMarketSnapshot snapshot = fixture.client.fetchMarketSnapshot(roundTripRequest());

        fixture.server.verify();
        assertThat(snapshot.offers()).hasSize(1);
        assertThat(snapshot.offers().getFirst().returnDate()).isNotNull();
        assertThat(snapshot.offers().getFirst().returnTransfers()).isEqualTo(1);
        assertThat(snapshot.offers().getFirst().outboundDurationMinutes()).isEqualTo(320);
        assertThat(snapshot.offers().getFirst().returnDurationMinutes()).isEqualTo(340);
        assertThat(snapshot.bestKnownFare()).hasToString("165");
    }

    @Test
    void fetchMarketSnapshotUsesExactDatesForExactRoundTripWatch() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(queryParam("departure_at", "2026-04-12"))
                .andExpect(queryParam("return_at", "2026-04-14"))
                .andExpect(queryParam("one_way", "false"))
                .andRespond(withSuccess(ROUND_TRIP_RESPONSE, MediaType.APPLICATION_JSON));

        TravelpayoutsMarketSnapshot snapshot = fixture.client.fetchMarketSnapshot(exactRoundTripRequest());

        fixture.server.verify();
        assertThat(snapshot.offers()).hasSize(1);
        assertThat(snapshot.offers().getFirst().returnDate()).isNotNull();
    }

    @Test
    void fetchMarketSnapshotRejectsMalformedResponses() {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andRespond(withSuccess("{\"data\":\"oops\",\"success\":true}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> fixture.client.fetchMarketSnapshot(oneWayRequest()))
                .isInstanceOf(TravelpayoutsResponseException.class)
                .hasMessageContaining("data");
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "ECONOMY, 0",
            "economy, 0",
            "BUSINESS, 1",
            "FIRST, 2"
    })
    void fetchMarketSnapshotSendsCabinClassAsTripClassCode(String cabinClass, String expectedTripClass) {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andExpect(queryParam("trip_class", expectedTripClass))
                .andRespond(withSuccess(ONE_WAY_RESPONSE, MediaType.APPLICATION_JSON));

        fixture.client.fetchMarketSnapshot(new PriceProvider.PriceRequest(
                java.util.UUID.randomUUID(),
                "TLV", "LON",
                cabinClass, "USD",
                RouteTripType.ONE_WAY,
                java.time.YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10), LocalDate.of(2026, 4, 20),
                null, null, null, null, null
        ));

        fixture.server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503})
    void fetchMarketSnapshotTreatsRateLimitAndServerErrorsAsRetryable(int statusCode) {
        TestFixture fixture = newFixture(enabledProperties());

        fixture.server.expect(requestTo(startsWith("https://api.travelpayouts.com/aviasales/v3/prices_for_dates")))
                .andRespond(withStatus(HttpStatus.valueOf(statusCode))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"retry later\"}"));

        assertThatThrownBy(() -> fixture.client.fetchMarketSnapshot(oneWayRequest()))
                .isInstanceOf(TravelpayoutsRetryableException.class)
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

    private static PriceProvider.PriceRequest oneWayRequest() {
        return new PriceProvider.PriceRequest(
                UUID.randomUUID(),
                "TLV",
                "LON",
                "ECONOMY",
                "USD",
                RouteTripType.ONE_WAY,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 4, 20),
                null,
                null,
                null,
                null,
                null
        );
    }

    private static PriceProvider.PriceRequest exactOneWayRequest() {
        return new PriceProvider.PriceRequest(
                UUID.randomUUID(),
                "TLV",
                "LON",
                "ECONOMY",
                "USD",
                RouteTripType.ONE_WAY,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 24),
                LocalDate.of(2026, 4, 24),
                null,
                null,
                null,
                null,
                null
        );
    }

    private static PriceProvider.PriceRequest roundTripRequest() {
        return new PriceProvider.PriceRequest(
                UUID.randomUUID(),
                "TLV",
                "PAR",
                "ECONOMY",
                "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 10),
                LocalDate.of(2026, 4, 12),
                LocalDate.of(2026, 4, 14),
                LocalDate.of(2026, 4, 17),
                3,
                4,
                1
        );
    }

    private static PriceProvider.PriceRequest exactRoundTripRequest() {
        return new PriceProvider.PriceRequest(
                UUID.randomUUID(),
                "TLV",
                "PAR",
                "ECONOMY",
                "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 4),
                LocalDate.of(2026, 4, 12),
                LocalDate.of(2026, 4, 12),
                LocalDate.of(2026, 4, 14),
                LocalDate.of(2026, 4, 14),
                3,
                3,
                1
        );
    }

    private record TestFixture(TravelpayoutsDataClient client, MockRestServiceServer server) {
    }
}
