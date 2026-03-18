package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Component
@ConditionalOnProperty(prefix = "skywatch.pricing.providers.travelpayouts", name = "enabled", havingValue = "true")
public class TravelpayoutsDataClient {

    private static final String PROVIDER_NAME = "travelpayouts";
    private static final String PRICES_FOR_DATES_PATH = "/aviasales/v3/prices_for_dates";
    private static final String ACCEPT_ENCODING_VALUE = "gzip, deflate";
    private static final int DEFAULT_LIMIT = 30;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final TravelpayoutsProperties properties;

    @Autowired
    public TravelpayoutsDataClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            TravelpayoutsProperties properties
    ) {
        this(buildRestClient(restClientBuilder, properties), objectMapper, properties);
    }

    TravelpayoutsDataClient(RestClient restClient, ObjectMapper objectMapper, TravelpayoutsProperties properties) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    public TravelpayoutsMarketSnapshot fetchMonthlyMarketSnapshot(TravelpayoutsMonthlyFareQuery query) {
        validateConfiguration();

        Instant observedAt = Instant.now();
        String rawJson = executeRequest(query);
        TravelpayoutsPricesForDatesResponse response = parseResponse(rawJson);

        if (!response.success()) {
            throw new TravelpayoutsResponseException("Travelpayouts returned an unsuccessful response");
        }

        List<TravelpayoutsFareOffer> offers = response.data().stream()
                .filter(payload -> payload.price() != null && payload.departureAt() != null)
                .map(payload -> toFareOffer(payload, response.currency(), query.currency()))
                .toList();

        BigDecimal bestKnownFare = offers.stream()
                .map(TravelpayoutsFareOffer::amount)
                .min(BigDecimal::compareTo)
                .orElse(null);

        return new TravelpayoutsMarketSnapshot(
                PROVIDER_NAME,
                observedAt,
                query.departureMonth(),
                bestKnownFare,
                offers,
                rawJson,
                true
        );
    }

    private void validateConfiguration() {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("Travelpayouts provider is disabled");
        }
        if (properties.getToken() == null || properties.getToken().isBlank()) {
            throw new IllegalStateException("TRAVELPAYOUTS_API_TOKEN is not configured");
        }
    }

    private String executeRequest(TravelpayoutsMonthlyFareQuery query) {
        try {
            String body = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder.path(PRICES_FOR_DATES_PATH)
                                .queryParam("origin", query.origin())
                                .queryParam("destination", query.destination())
                                .queryParam("departure_at", query.departureMonth())
                                .queryParam("one_way", true)
                                .queryParam("sorting", "price")
                                .queryParam("currency", query.requestCurrency())
                                .queryParam("limit", DEFAULT_LIMIT)
                                .queryParam("page", 1)
                                .queryParam("trip_class", tripClass(query.cabinClass()))
                                .queryParam("token", properties.getToken());

                        String market = query.market() != null ? query.market() : properties.getMarket();
                        if (market != null && !market.isBlank()) {
                            builder.queryParam("market", market);
                        }

                        return builder.build();
                    })
                    .retrieve()
                    .body(String.class);

            if (body == null || body.isBlank()) {
                throw new TravelpayoutsResponseException("Travelpayouts returned an empty response body");
            }

            return body;
        } catch (RestClientResponseException ex) {
            throw translateResponseException(ex);
        } catch (RestClientException ex) {
            throw new TravelpayoutsRetryableException("Failed to call Travelpayouts Data API", ex);
        }
    }

    private TravelpayoutsPricesForDatesResponse parseResponse(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            return TravelpayoutsPricesForDatesResponse.from(root);
        } catch (TravelpayoutsResponseException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new TravelpayoutsResponseException("Failed to parse Travelpayouts response", ex);
        }
    }

    private TravelpayoutsFareOffer toFareOffer(
            TravelpayoutsPriceOfferPayload payload,
            String responseCurrency,
            String fallbackCurrency
    ) {
        return new TravelpayoutsFareOffer(
                payload.price(),
                responseCurrency != null ? responseCurrency : fallbackCurrency,
                payload.departureAt(),
                payload.returnAt(),
                payload.transfers(),
                payload.airline(),
                payload.expiresAt(),
                payload.link()
        );
    }

    private TravelpayoutsClientException translateResponseException(RestClientResponseException ex) {
        HttpStatusCode statusCode = ex.getStatusCode();
        String message = "Travelpayouts request failed with HTTP " + statusCode.value();
        if (statusCode.value() == 429 || statusCode.is5xxServerError()) {
            return new TravelpayoutsRetryableException(message, ex);
        }
        return new TravelpayoutsClientException(message, ex);
    }

    private static RestClient buildRestClient(RestClient.Builder builder, TravelpayoutsProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.getConnectTimeout())
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.getReadTimeout());
        requestFactory.enableCompression(properties.isGzipEnabled());

        RestClient.Builder clientBuilder = builder.clone()
                .baseUrl(properties.getBaseUrl())
                .requestFactory(requestFactory);

        if (properties.isGzipEnabled()) {
            clientBuilder.defaultHeader(HttpHeaders.ACCEPT_ENCODING, ACCEPT_ENCODING_VALUE);
        }

        return clientBuilder.build();
    }

    private static int tripClass(String cabinClass) {
        return switch (cabinClass.toUpperCase()) {
            case "BUSINESS", "FIRST" -> 1;
            default -> 0;
        };
    }
}
