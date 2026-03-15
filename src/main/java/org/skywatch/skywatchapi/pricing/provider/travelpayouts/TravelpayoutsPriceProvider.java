package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.skywatch.skywatchapi.pricing.provider.PriceProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(
        prefix = "skywatch.pricing.providers.travelpayouts",
        name = "enabled",
        havingValue = "true"
)
public class TravelpayoutsPriceProvider implements PriceProvider {

    private final TravelpayoutsDataClient dataClient;

    public TravelpayoutsPriceProvider(TravelpayoutsDataClient dataClient) {
        this.dataClient = dataClient;
    }

    @Override
    public String name() {
        return "travelpayouts";
    }

    @Override
    public MarketSnapshot fetchMarketSnapshot(PriceRequest request) {
        TravelpayoutsMarketSnapshot snapshot = dataClient.fetchMonthlyMarketSnapshot(
                new TravelpayoutsMonthlyFareQuery(
                        request.origin(),
                        request.destination(),
                        request.currency(),
                        request.cabinClass(),
                        request.departureMonth(),
                        null
                )
        );

        List<PriceOffer> offers = snapshot.offers().stream()
                .map(offer -> new PriceOffer(
                        offer.amount(),
                        offer.currency(),
                        offer.departureDate(),
                        offer.returnDate(),
                        offer.transfers(),
                        offer.airline(),
                        offer.deepLink()
                ))
                .toList();

        String currency = snapshot.offers().stream()
                .findFirst()
                .map(TravelpayoutsFareOffer::currency)
                .orElse(request.currency());

        return new MarketSnapshot(
                snapshot.bestKnownFare(),
                currency,
                snapshot.observedAt(),
                snapshot.departureMonth(),
                offers,
                snapshot.rawJson(),
                snapshot.cached()
        );
    }
}
