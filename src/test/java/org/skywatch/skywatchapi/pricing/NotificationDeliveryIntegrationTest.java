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

    private static HttpServer webhookServer;
    private static final AtomicInteger responseStatus = new AtomicInteger(200);
    private static final BlockingQueue<String> receivedPayloads = new LinkedBlockingQueue<>();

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
    }

    @BeforeEach
    void resetWebhookServer() {
        responseStatus.set(200);
        receivedPayloads.clear();
    }

    @AfterAll
    static void stopWebhookServer() {
        if (webhookServer != null) {
            webhookServer.stop(0);
        }
    }

    @Test
    void drainMarksPendingNotificationAsSentAfterWebhookDelivery() throws InterruptedException {
        Route route = routeRepository.save(Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 4)));
        alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("210.00"), "USD", 30));

        pricingPoller.pollRoute(route);
        outboxWorker.drain();

        String body = receivedPayloads.poll(5, TimeUnit.SECONDS);
        String status = jdbc.queryForObject("select status from notification_outbox", String.class);
        Instant sentAt = jdbc.queryForObject("select sent_at from notification_outbox", Instant.class);

        assertThat(body).contains(route.getId().toString());
        assertThat(body).contains("\"price\":\"199.99\"");
        assertThat(status).isEqualTo("SENT");
        assertThat(sentAt).isNotNull();
    }

    @Test
    void drainSchedulesRetryWhenWebhookDeliveryFails() {
        responseStatus.set(500);

        Route route = routeRepository.save(Route.create("TLV", "ROM", "ECONOMY", "USD", YearMonth.of(2026, 4)));
        alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("210.00"), "USD", 30));

        pricingPoller.pollRoute(route);
        outboxWorker.drain();

        Integer attempts = jdbc.queryForObject("select attempts from notification_outbox", Integer.class);
        String status = jdbc.queryForObject("select status from notification_outbox", String.class);
        String lastError = jdbc.queryForObject("select last_error from notification_outbox", String.class);
        Instant nextAttemptAt = jdbc.queryForObject("select next_attempt_at from notification_outbox", Instant.class);

        assertThat(attempts).isEqualTo(1);
        assertThat(status).isEqualTo("PENDING");
        assertThat(lastError).isNotBlank();
        assertThat(nextAttemptAt).isAfter(Instant.now().minusSeconds(1));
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
            receivedPayloads.offer(new String(body, StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(responseStatus.get(), -1);
            exchange.close();
        });
        webhookServer.start();
    }
}
