package org.skywatch.skywatchapi.routes;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.routes.dto.RoutePageResponse;
import org.skywatch.skywatchapi.users.User;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class RouteControllerTest {

    private static final String API_KEY = "test-api-key";

    @Test
    void listPassesActiveFilterAndUserToService() {
        RouteService service = mock(RouteService.class);
        UserService userService = mock(UserService.class);
        UUID userId = UUID.randomUUID();
        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        RouteController controller = new RouteController(service, userService);
        Route activeRoute = route(UUID.randomUUID(), true);

        when(service.list(eq(true), eq(userId), any())).thenReturn(new PageImpl<>(
                List.of(activeRoute),
                PageRequest.of(0, 20),
                45
        ));

        RoutePageResponse response = controller.list(true, 0, 20, API_KEY);

        assertThat(response.content())
                .singleElement()
                .extracting("id", "active")
                .containsExactly(activeRoute.getId(), true);
        assertThat(response.page()).isZero();
        assertThat(response.size()).isEqualTo(20);
        assertThat(response.totalElements()).isEqualTo(45);
        assertThat(response.totalPages()).isEqualTo(3);
        verify(service).list(eq(true), eq(userId), argThat(pageable ->
                pageable.getPageNumber() == 0 && pageable.getPageSize() == 20
        ));
    }

    @Test
    void listCapsPageSizeAtOneHundred() {
        RouteService service = mock(RouteService.class);
        UserService userService = mock(UserService.class);
        UUID userId = UUID.randomUUID();
        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        RouteController controller = new RouteController(service, userService);

        when(service.list(eq(null), eq(userId), any())).thenReturn(new PageImpl<>(
                List.of(),
                PageRequest.of(2, 100),
                0
        ));

        RoutePageResponse response = controller.list(null, 2, 500, API_KEY);

        assertThat(response.page()).isEqualTo(2);
        assertThat(response.size()).isEqualTo(100);
        verify(service).list(eq(null), eq(userId), argThat(pageable ->
                pageable.getPageNumber() == 2 && pageable.getPageSize() == 100
        ));
    }

    @Test
    void pauseReturnsPausedRouteView() {
        RouteService service = mock(RouteService.class);
        UserService userService = mock(UserService.class);
        UUID userId = UUID.randomUUID();
        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        RouteController controller = new RouteController(service, userService);
        UUID routeId = UUID.randomUUID();
        Route pausedRoute = route(routeId, false);

        when(service.pause(routeId, userId)).thenReturn(pausedRoute);

        assertThat(controller.pause(routeId, API_KEY).active()).isFalse();
        verify(service).pause(routeId, userId);
    }

    @Test
    void resumeReturnsActiveRouteView() {
        RouteService service = mock(RouteService.class);
        UserService userService = mock(UserService.class);
        UUID userId = UUID.randomUUID();
        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        RouteController controller = new RouteController(service, userService);
        UUID routeId = UUID.randomUUID();
        Route resumedRoute = route(routeId, true);

        when(service.resume(routeId, userId)).thenReturn(resumedRoute);

        assertThat(controller.resume(routeId, API_KEY).active()).isTrue();
        verify(service).resume(routeId, userId);
    }

    @Test
    void deleteDelegatesToService() {
        RouteService service = mock(RouteService.class);
        UserService userService = mock(UserService.class);
        UUID userId = UUID.randomUUID();
        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        RouteController controller = new RouteController(service, userService);
        UUID routeId = UUID.randomUUID();

        controller.delete(routeId, API_KEY);

        verify(service).delete(routeId, userId);
    }

    private User userWithId(UUID id) {
        User user = User.create("test-hash");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Route route(UUID routeId, boolean active) {
        Route route = Route.create(
                "TLV", "PAR", "ECONOMY", "USD",
                RouteTripType.ROUND_TRIP,
                YearMonth.of(2026, 5),
                LocalDate.of(2026, 5, 18),
                LocalDate.of(2026, 5, 20),
                LocalDate.of(2026, 5, 21),
                LocalDate.of(2026, 5, 23),
                4, 4, 1
        );
        if (!active) {
            route.pause();
        }
        ReflectionTestUtils.setField(route, "id", routeId);
        ReflectionTestUtils.setField(route, "createdAt", Instant.parse("2026-03-20T10:00:00Z"));
        return route;
    }
}
