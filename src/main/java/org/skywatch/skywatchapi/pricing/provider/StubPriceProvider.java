package org.skywatch.skywatchapi.pricing.provider;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;

@Component
@Profile({"local", "docker"})
public class StubPriceProvider implements PriceProvider {

    private final Random random = new Random();

    @Override
    public String name() {
        return "stub";
    }

    @Override
    public Quote quote(UUID routeId, String origin, String destination, String cabinClass, String currency) {
        // deterministic-ish range so you can see “drops” later
        int base = 300 + random.nextInt(400);
        BigDecimal amount = BigDecimal.valueOf(base);
        String raw = "{\"provider\":\"stub\",\"note\":\"fake price\"}";
        return new Quote(amount, currency, Instant.now(), raw);
    }
}

// the profile annotation tells spring boot to only turn this class on if the application is running in local mode or in docker mode
// this is a demo stub profile in order to test out functionality ...