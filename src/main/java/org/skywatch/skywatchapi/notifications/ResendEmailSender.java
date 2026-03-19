package org.skywatch.skywatchapi.notifications;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.OffsetDateTime;
import java.util.List;

@Component
public class ResendEmailSender implements NotificationSender {

    private static final DateTimeFormatter LOCAL_DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter LOCAL_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter LOCAL_TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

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
                .append(payload.origin()).append(" to ").append(payload.destination()).append('\n')
                .append("Price: ").append(payload.price().toPlainString()).append(' ').append(payload.currency())
                .append(" (alert limit ").append(payload.targetPrice().toPlainString()).append(' ').append(payload.currency()).append(")\n\n")
                .append("Outbound: ").append(textLeg(payload.departureAt(), payload.departureOffset(), payload.origin(), payload.transfers(), payload.outboundDurationMinutes())).append('\n');

        if (payload.returnAt() != null) {
            body.append("Return: ").append(textLeg(payload.returnAt(), payload.returnOffset(), payload.destination(), payload.returnTransfers(), payload.returnDurationMinutes())).append('\n');
        }
        if (payload.stayDays() != null) {
            body.append("Stay days: ").append(payload.stayDays()).append('\n');
        }
        if (payload.airline() != null) {
            body.append("Airline: ").append(payload.airline()).append('\n');
        }
        if (payload.bookingUrl() != null) {
            body.append("Book now: ")
                    .append(payload.bookingUrl())
                    .append('\n');
        }

        return body.toString();
    }

    private String htmlBody(AlertNotificationPayload payload) {
        String route = escapeHtml(payload.origin()) + " to " + escapeHtml(payload.destination());
        String priceLine = escapeHtml(payload.price().toPlainString() + " " + payload.currency());
        String limitLine = escapeHtml(payload.targetPrice().toPlainString() + " " + payload.currency());
        String airline = payload.airline() == null ? "" : "<p class=\"meta\">Airline: " + escapeHtml(payload.airline()) + "</p>";
        String stayDays = payload.stayDays() == null ? "" : "<p class=\"meta\">Stay: " + payload.stayDays() + " days</p>";
        String bookingUrl = payload.bookingUrl() == null ? null : escapeHtml(payload.bookingUrl());

        String cards = payload.returnAt() == null
                ? "<tr><td class=\"stack\">" + legCardHtml(
                "Outbound",
                payload.departureAt(),
                payload.departureOffset(),
                payload.origin(),
                payload.transfers(),
                payload.outboundDurationMinutes()
        ) + "</td></tr>"
                : "<tr>"
                + "<td class=\"stack pr\">" + legCardHtml(
                "Outbound",
                payload.departureAt(),
                payload.departureOffset(),
                payload.origin(),
                payload.transfers(),
                payload.outboundDurationMinutes()
        ) + "</td>"
                + "<td class=\"stack pl\">" + legCardHtml(
                "Return",
                payload.returnAt(),
                payload.returnOffset(),
                payload.destination(),
                payload.returnTransfers(),
                payload.returnDurationMinutes()
        ) + "</td>"
                + "</tr>";

        String cta = bookingUrl == null
                ? ""
                : "<tr><td><table role=\"presentation\" width=\"100%\" class=\"card cta\"><tr><td>"
                + "<p class=\"ttl\">Ready to book?</p>"
                + "<p class=\"sub\">Open the latest matching search in Aviasales.</p>"
                + "<a class=\"btn\" href=\"" + bookingUrl + "\">Book Now</a>"
                + "</td></tr></table></td></tr>";

        return "<!doctype html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{margin:0;padding:0;background:#f3f5f7;color:#111827;font:15px/1.5 Arial,sans-serif}table{border-spacing:0;border-collapse:collapse}a{text-decoration:none}.wrap{width:100%;background:#f3f5f7}.main{max-width:640px;margin:0 auto}.pad{padding:24px 16px}.card{width:100%;background:#fff;border:1px solid #e5e7eb;border-radius:18px}.hero td,.leg td,.cta td{padding:20px}.eyebrow{margin:0 0 8px;font:700 11px/1 Arial,sans-serif;letter-spacing:.08em;text-transform:uppercase;color:#0f766e}.route{margin:0 0 10px;font:700 28px/1.15 Arial,sans-serif}.price{margin:0;font:700 34px/1 Arial,sans-serif}.sub,.meta{margin:8px 0 0;color:#6b7280}.grid td{width:50%;vertical-align:top}.pr{padding-right:8px}.pl{padding-left:8px}.ttl{margin:0 0 14px;font:700 18px/1.2 Arial,sans-serif}.row{padding:10px 0;border-top:1px solid #eef2f7}.row:first-of-type{padding-top:0;border-top:0}.k{display:block;margin:0 0 4px;font:700 11px/1 Arial,sans-serif;letter-spacing:.08em;text-transform:uppercase;color:#6b7280}.v{display:block;font:700 16px/1.3 Arial,sans-serif}.btn{display:inline-block;padding:13px 18px;border-radius:12px;background:#111827;color:#fff;font:700 14px/1 Arial,sans-serif}@media(max-width:620px){.pad{padding:16px 12px!important}.grid td,.stack{display:block!important;width:100%!important}.pr,.pl{padding:0 0 12px!important}.route{font-size:24px}.price{font-size:30px}.btn{display:block!important;text-align:center!important}}</style>"
                + "</head><body><table role=\"presentation\" class=\"wrap\" width=\"100%\"><tr><td class=\"pad\">"
                + "<table role=\"presentation\" class=\"main\" width=\"100%\">"
                + "<tr><td><table role=\"presentation\" width=\"100%\" class=\"card hero\"><tr><td>"
                + "<p class=\"eyebrow\">SkyWatch Flight Alert</p>"
                + "<h1 class=\"route\">" + route + "</h1>"
                + "<p class=\"price\">" + priceLine + "</p>"
                + "<p class=\"sub\">Alert limit: " + limitLine + "</p>"
                + stayDays
                + airline
                + "</td></tr></table></td></tr>"
                + "<tr><td height=\"12\"></td></tr>"
                + "<tr><td><table role=\"presentation\" width=\"100%\" class=\"grid\">" + cards + "</table></td></tr>"
                + "<tr><td height=\"12\"></td></tr>"
                + cta
                + "</table></td></tr></table></body></html>";
    }

    private String formatLocal(OffsetDateTime value, String originalOffsetId, String routeCode) {
        if (value == null) {
            return "-";
        }
        ZoneOffset displayOffset = parseOffset(originalOffsetId, value);
        OffsetDateTime localValue = value.withOffsetSameInstant(displayOffset);
        return "%s (%s local time, UTC%s)".formatted(
                LOCAL_DATE_TIME_FORMATTER.format(localValue),
                routeCode,
                formatOffset(displayOffset)
        );
    }

    private ZoneOffset parseOffset(String originalOffsetId, OffsetDateTime fallbackValue) {
        if (originalOffsetId == null || originalOffsetId.isBlank()) {
            return fallbackValue.getOffset();
        }
        return ZoneOffset.of(originalOffsetId);
    }

    private String formatOffset(ZoneOffset offset) {
        return "Z".equals(offset.getId()) ? "+00:00" : offset.getId();
    }

    private String formatDuration(int durationMinutes) {
        int hours = durationMinutes / 60;
        int minutes = durationMinutes % 60;
        if (hours == 0) {
            return "%dm".formatted(minutes);
        }
        if (minutes == 0) {
            return "%dh".formatted(hours);
        }
        return "%dh %02dm".formatted(hours, minutes);
    }

    private String textLeg(
            OffsetDateTime value,
            String originalOffsetId,
            String routeCode,
            Integer transfers,
            Integer durationMinutes
    ) {
        return "%s, %s, %s%s".formatted(
                formatLocalDate(value, originalOffsetId),
                formatLocalTime(value, originalOffsetId, routeCode),
                stopsLabel(transfers),
                durationMinutes == null ? "" : ", " + formatDuration(durationMinutes)
        );
    }

    private String legCardHtml(
            String title,
            OffsetDateTime value,
            String originalOffsetId,
            String routeCode,
            Integer transfers,
            Integer durationMinutes
    ) {
        return "<table role=\"presentation\" width=\"100%\" class=\"card leg\"><tr><td>"
                + "<p class=\"ttl\">" + escapeHtml(title) + "</p>"
                + detailRow("Date", escapeHtml(formatLocalDate(value, originalOffsetId)))
                + detailRow("Departure", escapeHtml(formatLocalTime(value, originalOffsetId, routeCode)))
                + detailRow("Stops", escapeHtml(stopsLabel(transfers)))
                + detailRow("Duration", durationMinutes == null ? "-" : escapeHtml(formatDuration(durationMinutes)))
                + "</td></tr></table>";
    }

    private String detailRow(String label, String value) {
        return "<div class=\"row\"><span class=\"k\">" + escapeHtml(label) + "</span><span class=\"v\">" + value + "</span></div>";
    }

    private String formatLocalDate(OffsetDateTime value, String originalOffsetId) {
        if (value == null) {
            return "-";
        }
        ZoneOffset displayOffset = parseOffset(originalOffsetId, value);
        return LOCAL_DATE_FORMATTER.format(value.withOffsetSameInstant(displayOffset));
    }

    private String formatLocalTime(OffsetDateTime value, String originalOffsetId, String routeCode) {
        if (value == null) {
            return "-";
        }
        ZoneOffset displayOffset = parseOffset(originalOffsetId, value);
        OffsetDateTime localValue = value.withOffsetSameInstant(displayOffset);
        return "%s (%s local)".formatted(LOCAL_TIME_FORMATTER.format(localValue), routeCode);
    }

    private String stopsLabel(Integer transfers) {
        if (transfers == null) {
            return "-";
        }
        if (transfers == 0) {
            return "Direct";
        }
        return transfers == 1 ? "1 stop" : "%d stops".formatted(transfers);
    }

    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder escaped = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(ch);
            }
        }
        return escaped.toString();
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
