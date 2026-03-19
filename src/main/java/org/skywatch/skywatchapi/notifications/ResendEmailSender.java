package org.skywatch.skywatchapi.notifications;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.format.DateTimeFormatter;
import java.time.OffsetDateTime;
import java.util.List;

@Component
public class ResendEmailSender implements NotificationSender {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX");

    private final NotificationProperties props;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public ResendEmailSender(NotificationProperties props, RestClient.Builder restClientBuilder, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder.baseUrl(props.resendBaseUrl()).build();
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public void send(String payload) {
        if (!props.emailEnabled()) {
            throw new IllegalStateException("Resend email delivery is not configured");
        }

        AlertNotificationPayload notificationPayload = parsePayload(payload);

        restClient.post()
                .uri("/emails")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + props.resend().apiKey())
                .header(HttpHeaders.USER_AGENT, "skywatch-api/0.0.1")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ResendSendEmailRequest(
                        props.resend().formattedFrom(),
                        List.of(props.resend().toEmail()),
                        subject(notificationPayload),
                        textBody(notificationPayload),
                        htmlBody(notificationPayload)
                ))
                .retrieve()
                .toBodilessEntity();
    }

    private AlertNotificationPayload parsePayload(String payload) {
        try {
            return objectMapper.readValue(payload, AlertNotificationPayload.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse alert notification payload for email delivery", ex);
        }
    }

    private String subject(AlertNotificationPayload payload) {
        return "SkyWatch alert: %s -> %s at %s %s".formatted(
                payload.origin(),
                payload.destination(),
                payload.price().toPlainString(),
                payload.currency()
        );
    }

    private String textBody(AlertNotificationPayload payload) {
        StringBuilder body = new StringBuilder()
                .append("SkyWatch found a matching trip.\n\n")
                .append("Route: ").append(payload.origin()).append(" -> ").append(payload.destination()).append('\n')
                .append("Trip type: ").append(payload.tripType()).append('\n')
                .append("Alert threshold (your max price): ").append(payload.targetPrice().toPlainString()).append(' ').append(payload.currency()).append('\n')
                .append("Matched price: ").append(payload.price().toPlainString()).append(' ').append(payload.currency()).append('\n')
                .append("Why you received this: ").append(payload.price().toPlainString()).append(' ').append(payload.currency())
                .append(" is at or below your alert threshold.\n")
                .append("Departure: ").append(format(payload.departureAt())).append('\n');

        if (payload.returnAt() != null) {
            body.append("Return: ").append(format(payload.returnAt())).append('\n');
        }
        if (payload.stayDays() != null) {
            body.append("Stay days: ").append(payload.stayDays()).append('\n');
        }
        if (payload.transfers() != null) {
            body.append("Outbound transfers: ").append(payload.transfers()).append('\n');
        }
        if (payload.returnTransfers() != null) {
            body.append("Return transfers: ").append(payload.returnTransfers()).append('\n');
        }
        if (payload.airline() != null) {
            body.append("Airline: ").append(payload.airline()).append('\n');
        }
        if (payload.bookingUrl() != null) {
            body.append("\nBooking link:\n")
                    .append(payload.bookingUrl())
                    .append('\n');
        }

        return body.toString();
    }

    private String htmlBody(AlertNotificationPayload payload) {
        StringBuilder body = new StringBuilder()
                .append("<h2>SkyWatch found a matching trip</h2>")
                .append("<p><strong>Route:</strong> ").append(payload.origin()).append(" &rarr; ").append(payload.destination()).append("</p>")
                .append("<p><strong>Trip type:</strong> ").append(payload.tripType()).append("</p>")
                .append("<p><strong>Alert threshold (your max price):</strong> ").append(payload.targetPrice().toPlainString()).append(' ').append(payload.currency()).append("</p>")
                .append("<p><strong>Matched price:</strong> ").append(payload.price().toPlainString()).append(' ').append(payload.currency()).append("</p>")
                .append("<p><strong>Why you received this:</strong> ")
                .append(payload.price().toPlainString()).append(' ').append(payload.currency())
                .append(" is at or below your alert threshold.</p>")
                .append("<p><strong>Departure:</strong> ").append(format(payload.departureAt())).append("</p>");

        if (payload.returnAt() != null) {
            body.append("<p><strong>Return:</strong> ").append(format(payload.returnAt())).append("</p>");
        }
        if (payload.stayDays() != null) {
            body.append("<p><strong>Stay days:</strong> ").append(payload.stayDays()).append("</p>");
        }
        if (payload.transfers() != null) {
            body.append("<p><strong>Outbound transfers:</strong> ").append(payload.transfers()).append("</p>");
        }
        if (payload.returnTransfers() != null) {
            body.append("<p><strong>Return transfers:</strong> ").append(payload.returnTransfers()).append("</p>");
        }
        if (payload.airline() != null) {
            body.append("<p><strong>Airline:</strong> ").append(payload.airline()).append("</p>");
        }
        if (payload.bookingUrl() != null) {
            body.append("<p><strong>Booking link:</strong> <a href=\"")
                    .append(payload.bookingUrl())
                    .append("\">Open booking link</a></p>")
                    .append("<p><code>")
                    .append(payload.bookingUrl())
                    .append("</code></p>");
        }

        return body.toString();
    }

    private String format(OffsetDateTime value) {
        return value == null ? "-" : DATE_TIME_FORMATTER.format(value);
    }

    private record ResendSendEmailRequest(
            String from,
            List<String> to,
            String subject,
            String text,
            String html
    ) {
    }
}
