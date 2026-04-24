package org.skywatch.skywatchapi.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteRepository;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:skywatch-security;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:schema-smoke.sql",
        "skywatch.pricing.providers.travelpayouts.enabled=false"
})
@ActiveProfiles("test")
class ApiKeySecurityIntegrationTest {

    private static final String OWNER_API_KEY = "owner-api-key";
    private static final String OTHER_API_KEY = "other-api-key";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient client = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RouteRepository routeRepository;

    @Autowired
    private UserService userService;

    @BeforeEach
    void resetState() {
        jdbc.execute("delete from notification_outbox");
        jdbc.execute("delete from alert_events");
        jdbc.execute("delete from alert_rules");
        jdbc.execute("delete from price_snapshots");
        jdbc.execute("delete from routes");
        jdbc.execute("delete from users");
    }

    @Test
    void publicDocumentationAndHealthDoNotRequireApiKey() throws Exception {
        HttpResponse<String> health = request("GET", "/actuator/health", null);
        assertThat(health.statusCode()).isEqualTo(200);

        HttpResponse<String> docs = request("GET", "/v3/api-docs", null);
        JsonNode body = json(docs);
        assertThat(docs.statusCode()).isEqualTo(200);
        assertThat(body.path("info").path("title").asText()).isEqualTo("SkyWatch API");
        assertThat(body.path("components").path("securitySchemes").path("ApiKeyAuth").path("type").asText()).isEqualTo("apiKey");
        assertThat(body.path("components").path("securitySchemes").path("ApiKeyAuth").path("in").asText()).isEqualTo("header");
        assertThat(body.path("components").path("securitySchemes").path("ApiKeyAuth").path("name").asText()).isEqualTo("X-API-Key");
    }

    @Test
    void routeScopedEndpointsRequireApiKey() throws Exception {
        UUID routeId = UUID.randomUUID();

        assertThat(request("GET", "/routes", null).statusCode()).isEqualTo(401);
        assertThat(request("GET", "/routes/" + routeId + "/alerts", null).statusCode()).isEqualTo(401);
        assertThat(request("GET", "/routes/" + routeId + "/prices/latest", null).statusCode()).isEqualTo(401);
    }

    @Test
    void ownedRoutesAreVisibleOnlyToTheirCreator() throws Exception {
        Route route = ownedRoute();

        HttpResponse<String> ownerResponse = get("/routes", OWNER_API_KEY);
        JsonNode ownerBody = json(ownerResponse);
        assertThat(ownerResponse.statusCode()).isEqualTo(200);
        assertThat(ownerBody.path("content")).hasSize(1);
        assertThat(ownerBody.path("content").get(0).path("id").asText()).isEqualTo(route.getId().toString());

        HttpResponse<String> otherResponse = get("/routes", OTHER_API_KEY);
        JsonNode otherBody = json(otherResponse);
        assertThat(otherResponse.statusCode()).isEqualTo(200);
        assertThat(otherBody.path("content")).isEmpty();
    }

    @Test
    void nestedRouteEndpointsRejectOtherUsersRoute() throws Exception {
        Route route = ownedRoute();

        assertThat(delete("/routes/" + route.getId(), OTHER_API_KEY).statusCode()).isEqualTo(403);
        assertThat(get("/routes/" + route.getId() + "/alerts", OTHER_API_KEY).statusCode()).isEqualTo(403);
        assertThat(get("/routes/" + route.getId() + "/prices/latest", OTHER_API_KEY).statusCode()).isEqualTo(403);
    }

    private Route ownedRoute() {
        UUID ownerId = userService.resolveUser(OWNER_API_KEY).getId();
        Route route = Route.create("TLV", "LON", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(ownerId);
        return routeRepository.saveAndFlush(route);
    }

    private HttpResponse<String> get(String path, String apiKey) throws Exception {
        return request("GET", path, apiKey);
    }

    private HttpResponse<String> delete(String path, String apiKey) throws Exception {
        return request("DELETE", path, apiKey);
    }

    private HttpResponse<String> request(String method, String path, String apiKey) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (apiKey != null) {
            request.header("X-API-Key", apiKey);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode json(HttpResponse<String> response) throws Exception {
        return JSON.readTree(response.body());
    }
}
