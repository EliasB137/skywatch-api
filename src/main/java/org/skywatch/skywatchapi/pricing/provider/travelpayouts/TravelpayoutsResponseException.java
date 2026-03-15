package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

public class TravelpayoutsResponseException extends TravelpayoutsClientException {

    public TravelpayoutsResponseException(String message) {
        super(message);
    }

    public TravelpayoutsResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}
