package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

public class TravelpayoutsClientException extends RuntimeException {

    public TravelpayoutsClientException(String message) {
        super(message);
    }

    public TravelpayoutsClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
