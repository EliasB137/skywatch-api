package org.skywatch.skywatchapi.pricing;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.pricing.dto.LatestPriceResponse;
import org.skywatch.skywatchapi.routes.Route;
import org.skywatch.skywatchapi.routes.RouteService;
import org.skywatch.skywatchapi.routes.RouteTripType;
import org.skywatch.skywatchapi.users.User;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PriceControllerTest {

    private static final String API_KEY = "test-api-key";

    @Test
    void pollNowTriggersRoutePollingAndReturnsLatestSnapshotView() {
        PriceSnapshotRepository snapshotRepository = mock(PriceSnapshotRepository.class);
        LatestPriceCache cache = mock(LatestPriceCache.class);
        RouteService routeService = mock(RouteService.class);
        UserService userService = mock(UserService.class);
        PriceResponseFactory responses = mock(PriceResponseFactory.class);
        PricingPoller pricingPoller = mock(PricingPoller.class);

        PriceController controller = new PriceController(
                snapshotRepository,
                cache,
                routeService,
                userService,
                responses,
                pricingPoller
        );

        Route route = Route.create("TLV", "MAD", "ECONOMY", "USD", YearMonth.of(2026, 5));
        UUID routeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(route, "id", routeId);
        PriceSnapshot snapshot = PriceSnapshot.of(
                routeId,
                "travelpayouts",
                new BigDecimal("140.00"),
                "USD",
                Instant.parse("2026-03-16T16:00:00Z"),
                "{\"data\":[]}"
        );
        LatestPriceResponse expected = new LatestPriceResponse(
                routeId,
                RouteTripType.ONE_WAY,
                "2026-05",
                LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 5, 31),
                null,
                null,
                null,
                null,
                null,
                "travelpayouts",
                new BigDecimal("140.00"),
                "USD",
                Instant.parse("2026-03-16T16:00:00Z")
        );

        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        when(routeService.getOwnedRoute(routeId, userId)).thenReturn(route);
        when(cache.get(routeId)).thenReturn(null);
        when(snapshotRepository.findTopByRouteIdOrderByObservedAtDesc(routeId)).thenReturn(Optional.of(snapshot));
        when(responses.fromSnapshot(route, snapshot)).thenReturn(expected);

        LatestPriceResponse actual = controller.pollNow(routeId, API_KEY);

        verify(pricingPoller).pollRoute(route);
        assertThat(actual).isEqualTo(expected);
    }

    private User userWithId(UUID id) {
        User user = User.create("test-hash");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
