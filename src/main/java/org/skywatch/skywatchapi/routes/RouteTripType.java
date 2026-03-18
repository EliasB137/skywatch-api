package org.skywatch.skywatchapi.routes;

public enum RouteTripType {
    ONE_WAY,
    ROUND_TRIP;

    public boolean isRoundTrip() {
        return this == ROUND_TRIP;
    }
}
