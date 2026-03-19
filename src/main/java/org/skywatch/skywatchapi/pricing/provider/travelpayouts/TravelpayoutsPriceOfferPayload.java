package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

record TravelpayoutsPriceOfferPayload(
        String link,
        OffsetDateTime departureAt,
        OffsetDateTime returnAt,
        String airline,
        BigDecimal price,
        Integer transfers,
        Integer returnTransfers,
        String originAirport,
        String destinationAirport,
        Integer duration,
        Integer outboundDuration,
        Integer returnDuration,
        Instant expiresAt
) {

    static TravelpayoutsPriceOfferPayload from(JsonNode node) {
        return new TravelpayoutsPriceOfferPayload(
                text(node, "link"),
                offsetDateTime(node, "departure_at"),
                offsetDateTime(node, "return_at"),
                text(node, "airline"),
                decimal(node, "price"),
                integer(node, "transfers"),
                integer(node, "return_transfers"),
                text(node, "origin_airport"),
                text(node, "destination_airport"),
                integer(node, "duration"),
                integer(node, "duration_to"),
                integer(node, "duration_back"),
                instant(node, "expires_at")
        );
    }

    private static String text(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || field.isNull()) {
            return null;
        }

        String value = field.asText();
        return value == null || value.isBlank() ? null : value;
    }

    private static BigDecimal decimal(JsonNode node, String fieldName) {
        String value = text(node, fieldName);
        if (value == null) {
            return null;
        }

        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer integer(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || field.isNull()) {
            return null;
        }

        if (field.canConvertToInt()) {
            return field.asInt();
        }

        try {
            return Integer.parseInt(field.asText());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static OffsetDateTime offsetDateTime(JsonNode node, String fieldName) {
        String value = text(node, fieldName);
        if (value == null) {
            return null;
        }

        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static Instant instant(JsonNode node, String fieldName) {
        String value = text(node, fieldName);
        if (value == null) {
            return null;
        }

        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
