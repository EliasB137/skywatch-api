package org.skywatch.skywatchapi.notifications;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WebhookSender implements NotificationSender {

    // sends HTTP requests
    private final RestClient rest;

    // holds the webhook url
    private final NotificationProperties props;

    public WebhookSender(NotificationProperties props, RestClient.Builder restClientBuilder) {
        this.props = props;
        this.rest = restClientBuilder.build();
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.WEBHOOK;
    }

    @Override
    public void send(String payload) {
        // safety check
        if (props.webhookUrl() == null || props.webhookUrl().isBlank()) {
            throw new IllegalStateException("WEBHOOK_URL is not configured");
        }

        // HTTp post request
        rest.post()
                .uri(props.webhookUrl())
                .contentType(MediaType.APPLICATION_JSON) // Tells the receiver: "I'm sending JSON"
                .body(payload) // The actual data (price, route, etc.)
                .retrieve() // Execute the call
                .toBodilessEntity(); // "I don't care what the other server says back, just send it."
    }
}
