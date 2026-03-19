package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Component
@ConditionalOnProperty(prefix = "skywatch.pricing.providers.travelpayouts", name = "enabled", havingValue = "true")
public class TravelpayoutsDataClient {

    private static final String PROVIDER_NAME = "travelpayouts";
    private static final String PRICES_FOR_DATES_PATH = "/aviasales/v3/prices_for_dates";
    private static final String ACCEPT_ENCODING_VALUE = "gzip, deflate";
    private static final int DEFAULT_LIMIT = 1000;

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

    public TravelpayoutsMarketSnapshot fetchMarketSnapshot(PriceProvider.PriceRequest request) {
        validateConfiguration();

        Instant observedAt = Instant.now();
        AggregatedOffers aggregatedOffers = aggregateOffers(request);
        BigDecimal bestKnownFare = aggregatedOffers.offers().stream()
                .map(TravelpayoutsFareOffer::amount)
                .min(BigDecimal::compareTo)
                .orElse(null);

        return new TravelpayoutsMarketSnapshot(
                PROVIDER_NAME,
                observedAt,
                request.departureMonth(),
                bestKnownFare,
                aggregatedOffers.offers(),
                aggregatedOffers.rawJson(),
                true
        );
    }

    private AggregatedOffers aggregateOffers(PriceProvider.PriceRequest request) {
        List<QueryWindow> queryWindows = request.tripType().isRoundTrip()
                ? roundTripWindows(request)
                : oneWayWindows(request);
        String resolvedCurrency = request.currency();
        LinkedHashMap<String, AggregatedOffer> offersByKey = new LinkedHashMap<>();

        for (QueryWindow queryWindow : queryWindows) {
            QueryResult queryResult = executeRequest(request, queryWindow);
            if (queryResult.currency() != null && !queryResult.currency().isBlank()) {
                resolvedCurrency = queryResult.currency().toUpperCase(Locale.ROOT);
            }

            for (TravelpayoutsPriceOfferPayload payload : queryResult.payloads()) {
                if (payload.price() == null || payload.departureAt() == null) {
                    continue;
                }

                TravelpayoutsFareOffer fareOffer = toFareOffer(payload, resolvedCurrency, request.currency());
                ObjectNode normalizedOffer = normalizeOfferNode(payload, fareOffer.currency());
                String key = offerKey(payload);
                AggregatedOffer current = offersByKey.get(key);

                if (current == null || fareOffer.amount().compareTo(current.fareOffer().amount()) < 0) {
                    offersByKey.put(key, new AggregatedOffer(fareOffer, normalizedOffer));
                }
            }
        }

        List<AggregatedOffer> sortedOffers = offersByKey.values().stream()
                .sorted(Comparator.comparing(offer -> offer.fareOffer().amount(), Comparator.nullsLast(BigDecimal::compareTo)))
                .toList();

        return new AggregatedOffers(
                sortedOffers.stream().map(AggregatedOffer::fareOffer).toList(),
                serializeNormalizedSnapshot(resolvedCurrency, sortedOffers)
        );
    }

    private List<QueryWindow> oneWayWindows(PriceProvider.PriceRequest request) {
        return request.departureMonths().stream()
                .map(month -> new QueryWindow(month, null, true))
                .toList();
    }

    private List<QueryWindow> roundTripWindows(PriceProvider.PriceRequest request) {
        ArrayList<QueryWindow> windows = new ArrayList<>();

        for (YearMonth departureMonth : request.departureMonths()) {
            for (YearMonth returnMonth : request.returnMonths()) {
                if (returnMonth.isBefore(departureMonth)) {
                    continue;
                }
                windows.add(new QueryWindow(departureMonth, returnMonth, false));
            }
        }

        return List.copyOf(windows);
    }

    private QueryResult executeRequest(PriceProvider.PriceRequest request, QueryWindow queryWindow) {
        String rawJson = executeRequest(
                request,
                queryWindow.departureMonth(),
                queryWindow.returnMonth(),
                queryWindow.oneWay()
        );
        TravelpayoutsPricesForDatesResponse response = parseResponse(rawJson);

        if (!response.success()) {
            throw new TravelpayoutsResponseException("Travelpayouts returned an unsuccessful response");
        }

        List<TravelpayoutsPriceOfferPayload> payloads = response.data().stream()
                .filter(payload -> payload.price() != null && payload.departureAt() != null)
                .toList();

        return new QueryResult(response.currency(), payloads);
    }

    private void validateConfiguration() {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("Travelpayouts provider is disabled");
        }
        if (properties.getToken() == null || properties.getToken().isBlank()) {
            throw new IllegalStateException("TRAVELPAYOUTS_API_TOKEN is not configured");
        }
    }

    private String executeRequest(
            PriceProvider.PriceRequest request,
            YearMonth departureMonth,
            YearMonth returnMonth,
            boolean oneWay
    ) {
        try {
            String body = restClient.get()
                    .uri(uriBuilder -> {
                        var builder = uriBuilder.path(PRICES_FOR_DATES_PATH)
                                .queryParam("origin", request.origin())
                                .queryParam("destination", request.destination())
                                .queryParam("departure_at", departureMonth)
                                .queryParam("one_way", oneWay)
                                .queryParam("sorting", "price")
                                .queryParam("currency", request.currency().toLowerCase(Locale.ROOT))
                                .queryParam("limit", DEFAULT_LIMIT)
                                .queryParam("page", 1)
                                .queryParam("trip_class", tripClass(request.cabinClass()))
                                .queryParam("token", properties.getToken());

                        if (returnMonth != null) {
                            builder.queryParam("return_at", returnMonth);
                        }

                        if (request.maxTransfers() != null && request.maxTransfers() == 0) {
                            builder.queryParam("direct", true);
                        }

                        String market = properties.getMarket();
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
                payload.returnTransfers(),
                outboundDurationMinutes(payload),
                returnDurationMinutes(payload),
                payload.airline(),
                payload.expiresAt(),
                payload.link()
        );
    }

    private ObjectNode normalizeOfferNode(TravelpayoutsPriceOfferPayload payload, String currency) {
        ObjectNode node = objectMapper.createObjectNode();
        if (payload.price() != null) {
            node.put("price", payload.price());
        }
        if (currency != null) {
            node.put("currency", currency);
        }
        if (payload.departureAt() != null) {
            node.put("departure_at", payload.departureAt().toString());
        }
        if (payload.returnAt() != null) {
            node.put("return_at", payload.returnAt().toString());
        }
        if (payload.transfers() != null) {
            node.put("transfers", payload.transfers());
        }
        if (payload.returnTransfers() != null) {
            node.put("return_transfers", payload.returnTransfers());
        }
        if (payload.airline() != null) {
            node.put("airline", payload.airline());
        }
        if (payload.originAirport() != null) {
            node.put("origin_airport", payload.originAirport());
        }
        if (payload.destinationAirport() != null) {
            node.put("destination_airport", payload.destinationAirport());
        }
        if (payload.duration() != null) {
            node.put("duration", payload.duration());
        }
        if (payload.outboundDuration() != null) {
            node.put("duration_to", payload.outboundDuration());
        }
        if (payload.returnDuration() != null) {
            node.put("duration_back", payload.returnDuration());
        }
        if (payload.expiresAt() != null) {
            node.put("expires_at", payload.expiresAt().toString());
        }
        if (payload.link() != null) {
            node.put("link", payload.link());
        }
        return node;
    }

    private String serializeNormalizedSnapshot(String currency, List<AggregatedOffer> offers) {
        try {
            ArrayNode data = objectMapper.createArrayNode();
            offers.stream()
                    .map(AggregatedOffer::normalizedNode)
                    .forEach(data::add);

            ObjectNode snapshot = objectMapper.createObjectNode();
            snapshot.put("success", true);
            snapshot.put("currency", currency.toLowerCase(Locale.ROOT));
            snapshot.set("data", data);
            return objectMapper.writeValueAsString(snapshot);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize normalized Travelpayouts snapshot", ex);
        }
    }

    private String offerKey(TravelpayoutsPriceOfferPayload payload) {
        if (payload.link() != null && !payload.link().isBlank()) {
            return payload.link();
        }

        return "%s|%s|%s|%s|%s".formatted(
                payload.departureAt(),
                payload.returnAt(),
                payload.price(),
                payload.airline(),
                payload.destinationAirport()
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
        return switch (cabinClass.toUpperCase(Locale.ROOT)) {
            case "BUSINESS", "FIRST" -> 1;
            default -> 0;
        };
    }

    private Integer outboundDurationMinutes(TravelpayoutsPriceOfferPayload payload) {
        if (payload.outboundDuration() != null) {
            return payload.outboundDuration();
        }
        return payload.returnAt() == null ? payload.duration() : null;
    }

    private Integer returnDurationMinutes(TravelpayoutsPriceOfferPayload payload) {
        return payload.returnDuration();
    }

    private record QueryWindow(YearMonth departureMonth, YearMonth returnMonth, boolean oneWay) {
    }

    private record QueryResult(String currency, List<TravelpayoutsPriceOfferPayload> payloads) {
    }

    private record AggregatedOffer(TravelpayoutsFareOffer fareOffer, ObjectNode normalizedNode) {
    }

    private record AggregatedOffers(List<TravelpayoutsFareOffer> offers, String rawJson) {
    }
}
