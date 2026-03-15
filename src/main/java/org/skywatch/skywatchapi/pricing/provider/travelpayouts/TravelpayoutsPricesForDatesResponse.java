package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

record TravelpayoutsPricesForDatesResponse(
        boolean success,
        String currency,
        List<TravelpayoutsPriceOfferPayload> data
) {

    static TravelpayoutsPricesForDatesResponse from(JsonNode root) {
        JsonNode dataNode = root.path("data");
        if (!dataNode.isArray()) {
            throw new TravelpayoutsResponseException("Travelpayouts response field 'data' must be an array");
        }

        List<TravelpayoutsPriceOfferPayload> payloads = new ArrayList<>();
        dataNode.forEach(node -> payloads.add(TravelpayoutsPriceOfferPayload.from(node)));

        return new TravelpayoutsPricesForDatesResponse(
                root.path("success").asBoolean(true),
                text(root, "currency"),
                List.copyOf(payloads)
        );
    }

    private static String text(JsonNode node, String fieldName) {
        JsonNode field = node.get(fieldName);
        if (field == null || field.isNull()) {
            return null;
        }

        String value = field.asText();
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }
}
