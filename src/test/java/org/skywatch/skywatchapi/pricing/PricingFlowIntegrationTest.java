package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.AlertEventRepository;
import org.skywatch.skywatchapi.alerts.AlertRule;
import org.skywatch.skywatchapi.alerts.AlertRuleRepository;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.skywatch.skywatchapi.routes.RouteService;
import org.skywatch.skywatchapi.support.IntegrationTestSupport;
import org.skywatch.skywatchapi.users.UserService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

class PricingFlowIntegrationTest extends IntegrationTestSupport {

    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @org.springframework.beans.factory.annotation.Autowired
    private PricingPoller pricingPoller;

    @org.springframework.beans.factory.annotation.Autowired
    private RouteRepository routeRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private RouteService routeService;

    @org.springframework.beans.factory.annotation.Autowired
    private UserService userService;

    @org.springframework.beans.factory.annotation.Autowired
    private PriceSnapshotRepository priceSnapshotRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private AlertRuleRepository alertRuleRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private AlertEventRepository alertEventRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private LatestPriceCache latestPriceCache;

    @Test
    void pollRoutePersistsSnapshotCachesLatestPriceAndQueuesNotification() throws Exception {
        Route route = routeRepository.save(Route.create("TLV", "LON", "ECONOMY", "USD", YearMonth.of(2026, 4)));
        AlertRule rule = alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("210.00"), "USD", 30));

        pricingPoller.pollRoute(route);

        PriceSnapshot snapshot = priceSnapshotRepository.findTopByRouteIdOrderByObservedAtDesc(route.getId())
                .orElseThrow();

        assertThat(snapshot.getProvider()).isEqualTo("integration-test-provider");
        assertThat(snapshot.getPriceAmount()).isEqualByComparingTo("199.99");
        assertThat(snapshot.getCurrency()).isEqualTo("USD");

        JsonNode rawJson = JSON_MAPPER.readTree(snapshot.getRaw());
        assertThat(rawJson.path("provider").asText()).isEqualTo("integration-test-provider");
        assertThat(rawJson.path("cached").asBoolean()).isFalse();

        String cachedJson = latestPriceCache.get(route.getId());
        JsonNode cachedNode = JSON_MAPPER.readTree(cachedJson);
        assertThat(cachedNode.path("routeId").asText()).isEqualTo(route.getId().toString());
        assertThat(cachedNode.path("departureMonth").asText()).isEqualTo("2026-04");
        assertThat(cachedNode.path("bestKnownFare").decimalValue()).isEqualByComparingTo("199.99");
        assertThat(cachedNode.path("currency").asText()).isEqualTo("USD");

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
        JsonNode outboxJson = JSON_MAPPER.readTree(outboxPayload);
        assertThat(outboxJson.path("ruleId").asText()).isEqualTo(rule.getId().toString());
        assertThat(outboxJson.path("routeId").asText()).isEqualTo(route.getId().toString());
        assertThat(outboxJson.path("price").decimalValue()).isEqualByComparingTo("199.99");
        assertThat(outboxJson.path("origin").asText()).isEqualTo("TLV");
        assertThat(outboxJson.path("destination").asText()).isEqualTo("LON");
        assertThat(outboxJson.path("tripType").asText()).isEqualTo("ONE_WAY");
    }

    @Test
    void deletingRouteRemovesDependentAlertsSnapshotsAndOutboxRows() {
        var testUser = userService.resolveUser("integration-test-key");
        Route r = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 6));
        r.setCreatedBy(testUser.getId());
        Route route = routeRepository.save(r);
        AlertRule rule = alertRuleRepository.save(AlertRule.create(route.getId(), new BigDecimal("250.00"), "USD", 30));

        pricingPoller.pollRoute(route);

        Long snapshotId = priceSnapshotRepository.findTopByRouteIdOrderByObservedAtDesc(route.getId())
                .map(PriceSnapshot::getId)
                .orElseThrow();
        Long alertEventId = alertEventRepository.findByRuleIdAndSnapshotId(rule.getId(), snapshotId)
                .map(event -> event.getId())
                .orElseThrow();

        routeService.delete(route.getId(), testUser.getId());

        assertThat(routeRepository.findById(route.getId())).isEmpty();
        assertThat(priceSnapshotRepository.findTopByRouteIdOrderByObservedAtDesc(route.getId())).isEmpty();
        assertThat(alertRuleRepository.findById(rule.getId())).isEmpty();
        assertThat(latestPriceCache.get(route.getId())).isNull();

        Integer alertEventCount = jdbc.queryForObject(
                "select count(*) from alert_events where id = ?",
                Integer.class,
                alertEventId
        );
        Integer outboxCount = jdbc.queryForObject(
                "select count(*) from notification_outbox where alert_event_id = ?",
                Integer.class,
                alertEventId
        );

        assertThat(alertEventCount).isZero();
        assertThat(outboxCount).isZero();
    }
}
