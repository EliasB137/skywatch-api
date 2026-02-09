package org.skywatch.skywatchapi.pricing.provider;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public interface PriceProvider {
    String name();// name of the company skyscanner expedia etc ...
    Quote quote(UUID routeId, String origin, String destination, String cabinClass, String currency);

    record Quote(BigDecimal amount, String currency, Instant observedAt, String raw) {}
}

// this file streamlines the architecture of working with multiple api's remember the example about
// having a chef and changing the chef this is the part that is between the chef and the resturant in order to make
// sure that the restaurant will work no matter which chef it is using
///////// decoupling ///////