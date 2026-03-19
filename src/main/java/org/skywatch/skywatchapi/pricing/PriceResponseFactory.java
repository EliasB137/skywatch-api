package org.skywatch.skywatchapi.pricing;

import org.skywatch.skywatchapi.pricing.dto.LatestPriceResponse;
import org.skywatch.skywatchapi.pricing.dto.PriceHistoryEntryResponse;
import org.skywatch.skywatchapi.pricing.dto.PriceOfferResponse;
import org.skywatch.skywatchapi.routes.Route;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.MissingNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

@Component
public class PriceResponseFactory {

    private static final String AVIASALES_BASE_URL = "https://www.aviasales.com";
    private static final int MAX_TOP_OFFERS = 3;

    private final ObjectMapper objectMapper;

    public PriceResponseFactory(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public LatestPriceResponse fromSnapshot(Route route, PriceSnapshot snapshot) {
        return new LatestPriceResponse(
                route.getId(),
                route.getTripType(),
                route.getDepartureMonth().toString(),
                route.getDepartureDateFrom(),
                route.getDepartureDateTo(),
                route.getReturnDateFrom(),
                route.getReturnDateTo(),
                route.getMinStayDays(),
                route.getMaxStayDays(),
                route.getMaxTransfers(),
                snapshot.getProvider(),
                snapshot.getPriceAmount(),
                snapshot.getCurrency(),
                snapshot.getObservedAt()
        );
    }

    public LatestPriceResponse fromCached(Route route, String cachedJson) {
        JsonNode root = readJson(cachedJson);
        return new LatestPriceResponse(
                route.getId(),
                route.getTripType(),
                route.getDepartureMonth().toString(),
                route.getDepartureDateFrom(),
                route.getDepartureDateTo(),
                route.getReturnDateFrom(),
                route.getReturnDateTo(),
                route.getMinStayDays(),
                route.getMaxStayDays(),
                route.getMaxTransfers(),
                text(root, "provider"),
                firstPresentDecimal(root, "bestKnownFare", "amount"),
                text(root, "currency"),
                instant(root, "observedAt")
        );
    }

    public PriceHistoryEntryResponse toHistoryEntry(Route route, PriceSnapshot snapshot, boolean includeRaw) {
        JsonNode rawJson = readJson(snapshot.getRaw());
        List<PriceOfferResponse> offers = extractOffers(route, snapshot, rawJson);

        return new PriceHistoryEntryResponse(
                snapshot.getId(),
                route.getId(),
                route.getTripType(),
                route.getDepartureMonth().toString(),
                route.getDepartureDateFrom(),
                route.getDepartureDateTo(),
                route.getReturnDateFrom(),
                route.getReturnDateTo(),
                route.getMinStayDays(),
                route.getMaxStayDays(),
                route.getMaxTransfers(),
                snapshot.getProvider(),
                snapshot.getPriceAmount(),
                snapshot.getCurrency(),
                snapshot.getObservedAt(),
                offers.size(),
                offers.stream().limit(MAX_TOP_OFFERS).toList(),
                includeRaw ? rawJson : null
        );
    }

    private List<PriceOfferResponse> extractOffers(Route route, PriceSnapshot snapshot, JsonNode rawJson) {
        List<PriceOfferResponse> offers = switch (snapshot.getProvider()) {
            case "travelpayouts" -> extractTravelpayoutsOffers(snapshot, rawJson);
            default -> extractStubOffers(snapshot, rawJson);
        };

        return offers.stream()
                .filter(offer -> route.matchesOffer(
                        offer.departureAt(),
                        offer.returnAt(),
                        offer.transfers(),
                        offer.returnTransfers()
                ))
                .sorted(Comparator.comparing(
                        PriceOfferResponse::price,
                        Comparator.nullsLast(BigDecimal::compareTo)
                ))
                .toList();
    }

    private List<PriceOfferResponse> extractTravelpayoutsOffers(PriceSnapshot snapshot, JsonNode rawJson) {
        String currency = text(rawJson, "currency");
        if (currency == null || currency.isBlank()) {
            currency = snapshot.getCurrency();
        }

        JsonNode data = rawJson.path("data");
        if (!data.isArray()) {
            return List.of();
        }

        String resolvedCurrency = currency.toUpperCase();
        return toList(data).stream()
                .map(node -> new PriceOfferResponse(
                        decimal(node, "price"),
                        resolvedCurrency,
                        offsetDateTime(node, "departure_at"),
                        offsetDateTime(node, "return_at"),
                        integer(node, "transfers"),
                        integer(node, "return_transfers"),
                        stayDays(offsetDateTime(node, "departure_at"), offsetDateTime(node, "return_at")),
                        text(node, "airline"),
                        text(node, "origin_airport"),
                        text(node, "destination_airport"),
                        outboundDurationMinutes(node),
                        returnDurationMinutes(node),
                        instant(node, "expires_at"),
                        text(node, "link"),
                        aviasalesBookingUrl(text(node, "link"))
                ))
                .toList();
    }

    private List<PriceOfferResponse> extractStubOffers(PriceSnapshot snapshot, JsonNode rawJson) {
        JsonNode offers = rawJson.path("offers");
        if (!offers.isArray()) {
            return List.of();
        }

        return toList(offers).stream()
                .map(node -> new PriceOfferResponse(
                        decimal(node, "amount"),
                        text(node, "currency") == null ? snapshot.getCurrency() : text(node, "currency").toUpperCase(),
                        offsetDateTime(node, "departureAt"),
                        offsetDateTime(node, "returnAt"),
                        integer(node, "transfers"),
                        integer(node, "returnTransfers"),
                        stayDays(offsetDateTime(node, "departureAt"), offsetDateTime(node, "returnAt")),
                        text(node, "airline"),
                        null,
                        null,
                        integer(node, "outboundDurationMinutes"),
                        integer(node, "returnDurationMinutes"),
                        instant(node, "expiresAt"),
                        text(node, "deepLink"),
                        text(node, "deepLink")
                ))
                .toList();
    }

    private String aviasalesBookingUrl(String linkPath) {
        if (linkPath == null || linkPath.isBlank()) {
            return null;
        }

        if (linkPath.startsWith("http://") || linkPath.startsWith("https://")) {
            return linkPath;
        }

        if (linkPath.startsWith("/")) {
            return AVIASALES_BASE_URL + linkPath;
        }

        return AVIASALES_BASE_URL + "/" + linkPath;
    }

    private JsonNode readJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return MissingNode.getInstance();
        }

        try {
            return objectMapper.readTree(rawJson);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse stored snapshot JSON", ex);
        }
    }

    private List<JsonNode> toList(JsonNode arrayNode) {
        if (!arrayNode.isArray()) {
            return List.of();
        }

        java.util.ArrayList<JsonNode> nodes = new java.util.ArrayList<>();
        arrayNode.forEach(nodes::add);
        return List.copyOf(nodes);
    }

    private String text(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? null : text;
    }

    private BigDecimal firstPresentDecimal(JsonNode node, String... fieldNames) {
        for (String fieldName : fieldNames) {
            BigDecimal value = decimal(node, fieldName);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private BigDecimal decimal(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (value.isNumber()) {
            return value.decimalValue();
        }
        String text = value.asText();
        if (text == null || text.isBlank()) {
            return null;
        }
        return new BigDecimal(text);
    }

    private Integer integer(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        return value.isNumber() ? value.intValue() : Integer.valueOf(value.asText());
    }

    private Instant instant(JsonNode node, String fieldName) {
        String text = text(node, fieldName);
        return text == null ? null : Instant.parse(text);
    }

    private OffsetDateTime offsetDateTime(JsonNode node, String fieldName) {
        String text = text(node, fieldName);
        return text == null ? null : OffsetDateTime.parse(text);
    }

    private Integer stayDays(OffsetDateTime departureAt, OffsetDateTime returnAt) {
        if (departureAt == null || returnAt == null) {
            return null;
        }

        return Math.toIntExact(java.time.temporal.ChronoUnit.DAYS.between(
                departureAt.toLocalDate(),
                returnAt.toLocalDate()
        ) + 1);
    }

    private Integer outboundDurationMinutes(JsonNode node) {
        Integer outbound = integer(node, "duration_to");
        if (outbound != null) {
            return outbound;
        }
        return offsetDateTime(node, "return_at") == null ? integer(node, "duration") : null;
    }

    private Integer returnDurationMinutes(JsonNode node) {
        return integer(node, "duration_back");
    }
}
