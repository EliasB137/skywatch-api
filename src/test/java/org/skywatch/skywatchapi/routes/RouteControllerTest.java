package org.skywatch.skywatchapi.routes;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RouteControllerTest {

    @Test
    void listPassesActiveFilterToService() {
        RouteService service = mock(RouteService.class);
        RouteController controller = new RouteController(service);
        Route activeRoute = route(UUID.randomUUID(), true);

        when(service.list(true)).thenReturn(List.of(activeRoute));

        assertThat(controller.list(true))
                .singleElement()
                .extracting("id", "active")
                .containsExactly(activeRoute.getId(), true);
        verify(service).list(true);
    }

    @Test
    void pauseReturnsPausedRouteView() {
        RouteService service = mock(RouteService.class);
        RouteController controller = new RouteController(service);
        UUID routeId = UUID.randomUUID();
        Route pausedRoute = route(routeId, false);

        when(service.pause(routeId)).thenReturn(pausedRoute);

        assertThat(controller.pause(routeId).active()).isFalse();
        verify(service).pause(routeId);
    }

    @Test
    void resumeReturnsActiveRouteView() {
        RouteService service = mock(RouteService.class);
        RouteController controller = new RouteController(service);
        UUID routeId = UUID.randomUUID();
        Route resumedRoute = route(routeId, true);

        when(service.resume(routeId)).thenReturn(resumedRoute);

        assertThat(controller.resume(routeId).active()).isTrue();
        verify(service).resume(routeId);
    }

    @Test
    void deleteDelegatesToService() {
        RouteService service = mock(RouteService.class);
        RouteController controller = new RouteController(service);
        UUID routeId = UUID.randomUUID();

        controller.delete(routeId);

        verify(service).delete(routeId);
    }

    private Route route(UUID routeId, boolean active) {
        Route route = Route.create(
                "TLV",
                "PAR",
                "ECONOMY",
                "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 5),
                LocalDate.of(2026, 5, 18),
                LocalDate.of(2026, 5, 20),
                LocalDate.of(2026, 5, 21),
                LocalDate.of(2026, 5, 23),
                4,
                4,
                1
        );
        if (!active) {
            route.pause();
        }
        ReflectionTestUtils.setField(route, "id", routeId);
        ReflectionTestUtils.setField(route, "createdAt", Instant.parse("2026-03-20T10:00:00Z"));
        return route;
    }
}
