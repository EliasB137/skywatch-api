package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.AlertEventRepository;
import org.skywatch.skywatchapi.alerts.AlertRule;
import org.skywatch.skywatchapi.alerts.AlertRuleRepository;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.skywatch.skywatchapi.support.IntegrationTestSupport;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class PricingFlowIntegrationTest extends IntegrationTestSupport {

    @org.springframework.beans.factory.annotation.Autowired
    private PricingPoller pricingPoller;

    @org.springframework.beans.factory.annotation.Autowired
    private RouteRepository routeRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private PriceSnapshotRepository priceSnapshotRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private AlertRuleRepository alertRuleRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private AlertEventRepository alertEventRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private LatestPriceCache latestPriceCache;

    @Test
    void pollRoutePersistsSnapshotCachesLatestPriceAndQueuesNotification() {
        Route route = routeRepository.save(Route.create("TLV", "LON", "ECONOMY", "USD"));
        AlertRule rule = alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("210.00"), "USD", 30));

        pricingPoller.pollRoute(route);

        PriceSnapshot snapshot = priceSnapshotRepository.findTopByRouteIdOrderByObservedAtDesc(route.getId())
                .orElseThrow();

        assertThat(snapshot.getProvider()).isEqualTo("integration-test-provider");
        assertThat(snapshot.getPriceAmount()).isEqualByComparingTo("199.99");
        assertThat(snapshot.getCurrency()).isEqualTo("USD");
        assertThat(snapshot.getRaw()).isEqualTo("{\"provider\":\"integration-test-provider\",\"cached\":false}");

        String cachedJson = latestPriceCache.get(route.getId());
        assertThat(cachedJson).contains(route.getId().toString());
        assertThat(cachedJson).contains("\"amount\":\"199.99\"");
        assertThat(cachedJson).contains("\"currency\":\"USD\"");

        var event = alertEventRepository.findByRuleIdAndSnapshotId(rule.getId(), snapshot.getId())
                .orElseThrow();

        Integer outboxCount = jdbc.queryForObject(
                "select count(*) from notification_outbox where alert_event_id = ?",
                Integer.class,
                event.getId()
        );
        String outboxStatus = jdbc.queryForObject(
                "select status from notification_outbox where alert_event_id = ?",
                String.class,
                event.getId()
        );
        String outboxPayload = jdbc.queryForObject(
                "select payload from notification_outbox where alert_event_id = ?",
                String.class,
                event.getId()
        );

        assertThat(outboxCount).isEqualTo(1);
        assertThat(outboxStatus).isEqualTo("PENDING");
        assertThat(outboxPayload).contains(rule.getId().toString());
        assertThat(outboxPayload).contains(route.getId().toString());
        assertThat(outboxPayload).contains("\"price\":\"199.99\"");
    }
}
