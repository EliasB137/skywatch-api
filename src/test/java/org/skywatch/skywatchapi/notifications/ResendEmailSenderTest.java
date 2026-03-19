package org.skywatch.skywatchapi.notifications;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ResendEmailSenderTest {

    @Test
    void sendBuildsResendEmailRequestFromAlertPayload() throws Exception {
        NotificationProperties props = new NotificationProperties(
                "",
                20,
                8,
                5,
                new NotificationProperties.ResendProperties(
                        true,
                        "re_test_key",
                        "https://api.resend.com",
                        "onboarding@resend.dev",
                        "SkyWatch",
                        "delivered@resend.dev"
                )
        );

        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.resend.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        AlertNotificationPayload payload = new AlertNotificationPayload(
                1L,
                UUID.randomUUID(),
                UUID.randomUUID(),
                "TLV",
                "PAR",
                "ECONOMY",
                org.skywatch.skywatchapi.routes.RouteTripType.ROUND_TRIP,
                new BigDecimal("350.00"),
                new BigDecimal("276.00"),
                "USD",
                Instant.parse("2026-03-19T10:15:30Z"),
                OffsetDateTime.parse("2026-06-11T18:35:00+03:00"),
                "+03:00",
                OffsetDateTime.parse("2026-06-14T06:10:00+02:00"),
                "+02:00",
                4,
                0,
                1,
                305,
                355,
                "TO",
                "https://www.aviasales.com/search/test"
        );

        server.expect(requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer re_test_key"))
                .andExpect(header(HttpHeaders.USER_AGENT, "skywatch-api/0.0.1"))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().string(containsString("\"from\":\"SkyWatch <onboarding@resend.dev>\"")))
                .andExpect(content().string(containsString("\"to\":[\"delivered@resend.dev\"]")))
                .andExpect(content().string(containsString("\"subject\":\"SkyWatch alert: TLV -> PAR at 276.00 USD\"")))
                .andExpect(content().string(containsString("Alert threshold (your max price)")))
                .andExpect(content().string(containsString("Why you received this")))
                .andExpect(content().string(containsString("2026-06-11 18:35 (TLV local time, UTC+03:00)")))
                .andExpect(content().string(containsString("2026-06-14 06:10 (PAR local time, UTC+02:00)")))
                .andExpect(content().string(containsString("Outbound duration")))
                .andExpect(content().string(containsString("5h 05m")))
                .andExpect(content().string(containsString("Return duration")))
                .andExpect(content().string(containsString("5h 55m")))
                .andExpect(content().string(containsString("https://www.aviasales.com/search/test")))
                .andRespond(withSuccess("{\"id\":\"email_123\"}", MediaType.APPLICATION_JSON));

        ResendEmailSender sender = new ResendEmailSender(props, builder, new ObjectMapper());
        sender.send(new ObjectMapper().writeValueAsString(payload));

        server.verify();
    }
}
