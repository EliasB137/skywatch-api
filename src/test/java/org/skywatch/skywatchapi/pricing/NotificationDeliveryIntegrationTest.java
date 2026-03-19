package org.skywatch.skywatchapi.pricing;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.AlertRule;
import org.skywatch.skywatchapi.alerts.AlertRuleRepository;
import org.skywatch.skywatchapi.notifications.OutboxWorker;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.skywatch.skywatchapi.support.IntegrationTestSupport;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.YearMonth;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationDeliveryIntegrationTest extends IntegrationTestSupport {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    private static HttpServer webhookServer;
    private static final AtomicInteger webhookResponseStatus = new AtomicInteger(200);
    private static final AtomicInteger resendResponseStatus = new AtomicInteger(200);
    private static final BlockingQueue<String> receivedWebhookPayloads = new LinkedBlockingQueue<>();
    private static final BlockingQueue<String> receivedEmailRequests = new LinkedBlockingQueue<>();

    @org.springframework.beans.factory.annotation.Autowired
    private PricingPoller pricingPoller;

    @org.springframework.beans.factory.annotation.Autowired
    private RouteRepository routeRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private AlertRuleRepository alertRuleRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private OutboxWorker outboxWorker;

    @DynamicPropertySource
    static void registerWebhookProperties(DynamicPropertyRegistry registry) {
        ensureWebhookServer();
        registry.add(
                "skywatch.notifications.webhook-url",
                () -> "http://localhost:" + webhookServer.getAddress().getPort() + "/webhook"
        );
        registry.add("skywatch.notifications.resend.enabled", () -> true);
        registry.add("skywatch.notifications.resend.api-key", () -> "re_test_key");
        registry.add(
                "skywatch.notifications.resend.base-url",
                () -> "http://localhost:" + webhookServer.getAddress().getPort()
        );
        registry.add("skywatch.notifications.resend.from-email", () -> "onboarding@resend.dev");
        registry.add("skywatch.notifications.resend.from-name", () -> "SkyWatch");
        registry.add("skywatch.notifications.resend.to-email", () -> "delivered@resend.dev");
    }

    @BeforeEach
    void resetWebhookServer() {
        webhookResponseStatus.set(200);
        resendResponseStatus.set(200);
        receivedWebhookPayloads.clear();
        receivedEmailRequests.clear();
    }

    @AfterAll
    static void stopWebhookServer() {
        if (webhookServer != null) {
            webhookServer.stop(0);
        }
    }

    @Test
    void drainMarksPendingNotificationsAsSentAfterWebhookAndEmailDelivery() throws InterruptedException {
        Route route = routeRepository.save(Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 4)));
        alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("210.00"), "USD", 30));

        pricingPoller.pollRoute(route);
        outboxWorker.drain();

        String webhookBody = receivedWebhookPayloads.poll(5, TimeUnit.SECONDS);
        String emailRequest = receivedEmailRequests.poll(5, TimeUnit.SECONDS);
        Integer outboxCount = jdbc.queryForObject("select count(*) from notification_outbox", Integer.class);
        Integer sentCount = jdbc.queryForObject("select count(*) from notification_outbox where status = 'SENT'", Integer.class);
        JsonNode webhookJson = JSON_MAPPER.readTree(webhookBody);

        assertThat(webhookJson.path("routeId").asText()).isEqualTo(route.getId().toString());
        assertThat(webhookJson.path("price").decimalValue()).isEqualByComparingTo("199.99");
        assertThat(emailRequest).contains("\"to\":[\"delivered@resend.dev\"]");
        assertThat(emailRequest).contains("\"subject\":\"SkyWatch alert: TLV -> PAR at 199.99 USD\"");
        assertThat(outboxCount).isEqualTo(2);
        assertThat(sentCount).isEqualTo(2);
    }

    @Test
    void drainSchedulesRetryWhenWebhookDeliveryFailsButEmailSucceeds() {
        webhookResponseStatus.set(500);

        Route route = routeRepository.save(Route.create("TLV", "ROM", "ECONOMY", "USD", YearMonth.of(2026, 4)));
        alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("210.00"), "USD", 30));

        pricingPoller.pollRoute(route);
        outboxWorker.drain();

        Integer webhookAttempts = jdbc.queryForObject(
                "select attempts from notification_outbox where channel = 'WEBHOOK'",
                Integer.class
        );
        String webhookStatus = jdbc.queryForObject(
                "select status from notification_outbox where channel = 'WEBHOOK'",
                String.class
        );
        String webhookLastError = jdbc.queryForObject(
                "select last_error from notification_outbox where channel = 'WEBHOOK'",
                String.class
        );
        Instant webhookNextAttemptAt = jdbc.queryForObject(
                "select next_attempt_at from notification_outbox where channel = 'WEBHOOK'",
                Instant.class
        );
        String emailStatus = jdbc.queryForObject(
                "select status from notification_outbox where channel = 'EMAIL'",
                String.class
        );

        assertThat(webhookAttempts).isEqualTo(1);
        assertThat(webhookStatus).isEqualTo("PENDING");
        assertThat(webhookLastError).isNotBlank();
        assertThat(webhookNextAttemptAt).isAfter(Instant.now().minusSeconds(1));
        assertThat(emailStatus).isEqualTo("SENT");
    }

    private static synchronized void ensureWebhookServer() {
        if (webhookServer != null) {
            return;
        }

        try {
            webhookServer = HttpServer.create(new InetSocketAddress(0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start test webhook server", ex);
        }

        webhookServer.createContext("/webhook", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            receivedWebhookPayloads.offer(new String(body, StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(webhookResponseStatus.get(), -1);
            exchange.close();
        });
        webhookServer.createContext("/emails", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            receivedEmailRequests.offer(new String(body, StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(resendResponseStatus.get(), -1);
            exchange.close();
        });
        webhookServer.start();
    }
}
