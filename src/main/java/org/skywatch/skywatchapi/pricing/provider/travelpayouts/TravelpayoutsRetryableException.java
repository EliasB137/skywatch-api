package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

public class TravelpayoutsRetryableException extends TravelpayoutsClientException {

    public TravelpayoutsRetryableException(String message) {
        super(message);
    }

    public TravelpayoutsRetryableException(String message, Throwable cause) {
        super(message, cause);
    }
}
