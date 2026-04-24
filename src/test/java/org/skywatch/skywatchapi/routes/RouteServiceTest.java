package org.skywatch.skywatchapi.routes;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.AlertRuleRepository;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RouteServiceTest {

    @Test
    void createUsesExplicitDepartureMonthWhenProvided() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                null, "2026-04",
                null, null, null, null, null, null, null
        ), userId);

        assertThat(route.getTripType()).isEqualTo(RouteTripType.ONE_WAY);
        assertThat(route.getOrigin()).isEqualTo("TLV");
        assertThat(route.getDestination()).isEqualTo("PAR");
        assertThat(route.getCabinClass()).isEqualTo("ECONOMY");
        assertThat(route.getCurrency()).isEqualTo("USD");
        assertThat(route.getDepartureMonth()).isEqualTo(YearMonth.of(2026, 4));
        assertThat(route.getDepartureDateFrom()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(route.getDepartureDateTo()).isEqualTo(LocalDate.of(2026, 4, 30));
        assertThat(route.getReturnDateFrom()).isNull();
        assertThat(route.getReturnDateTo()).isNull();
        assertThat(route.getMinStayDays()).isNull();
        assertThat(route.getMaxStayDays()).isNull();
        assertThat(route.getMaxTransfers()).isNull();
        assertThat(route.getCreatedBy()).isEqualTo(userId);
    }

    @Test
    void createDefaultsDepartureMonthFromConfiguredOffsetWhenMissing() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 2);

        Route route = service.create(new CreateRouteRequest(
                "jfk", "lon", "economy", "usd",
                null, null, null, null, null, null, null, null, null
        ), userId);

        YearMonth expectedMonth = YearMonth.now(ZoneOffset.UTC).plusMonths(2);
        assertThat(route.getTripType()).isEqualTo(RouteTripType.ONE_WAY);
        assertThat(route.getDepartureMonth()).isEqualTo(expectedMonth);
        assertThat(route.getDepartureDateFrom()).isEqualTo(expectedMonth.atDay(1));
        assertThat(route.getDepartureDateTo()).isEqualTo(expectedMonth.atEndOfMonth());
    }

    @Test
    void createUsesExplicitOneWayTripWindowAndTransferCap() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                RouteTripType.ONE_WAY, "2026-05",
                LocalDate.of(2026, 5, 10), LocalDate.of(2026, 5, 20),
                null, null, null, null, 1
        ), userId);

        assertThat(route.getTripType()).isEqualTo(RouteTripType.ONE_WAY);
        assertThat(route.getDepartureMonth()).isEqualTo(YearMonth.of(2026, 5));
        assertThat(route.getDepartureDateFrom()).isEqualTo(LocalDate.of(2026, 5, 10));
        assertThat(route.getDepartureDateTo()).isEqualTo(LocalDate.of(2026, 5, 20));
        assertThat(route.getMaxTransfers()).isEqualTo(1);
    }

    @Test
    void createBuildsRoundTripWindowsAndStayRange() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                RouteTripType.ROUND_TRIP, "2026-03",
                LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 3, 14), LocalDate.of(2026, 3, 17),
                3, 3, 1
        ), userId);

        assertThat(route.getTripType()).isEqualTo(RouteTripType.ROUND_TRIP);
        assertThat(route.getDepartureMonth()).isEqualTo(YearMonth.of(2026, 3));
        assertThat(route.getDepartureDateFrom()).isEqualTo(LocalDate.of(2026, 3, 10));
        assertThat(route.getDepartureDateTo()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(route.getReturnDateFrom()).isEqualTo(LocalDate.of(2026, 3, 14));
        assertThat(route.getReturnDateTo()).isEqualTo(LocalDate.of(2026, 3, 17));
        assertThat(route.getMinStayDays()).isEqualTo(3);
        assertThat(route.getMaxStayDays()).isEqualTo(3);
        assertThat(route.getMaxTransfers()).isEqualTo(1);
    }

    @Test
    void createRejectsImpossibleRoundTripConstraints() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        stubDuplicateLookup(repository);
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        assertThatThrownBy(() -> service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                RouteTripType.ROUND_TRIP, "2026-03",
                LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 3, 14), LocalDate.of(2026, 3, 17),
                9, 9, 1
        ), userId))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("do not overlap");
    }

    @Test
    void listReturnsOnlyRoutesMatchingActiveFilter() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        Route activeRoute = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        Route inactiveRoute = Route.create("JFK", "LON", "ECONOMY", "USD", YearMonth.of(2026, 6));
        inactiveRoute.pause();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);
        PageRequest pageable = PageRequest.of(0, 20);

        when(repository.findByActiveAndCreatedBy(true, userId, pageable))
                .thenReturn(new PageImpl<>(List.of(activeRoute), pageable, 1));
        when(repository.findByActiveAndCreatedBy(false, userId, pageable))
                .thenReturn(new PageImpl<>(List.of(inactiveRoute), pageable, 1));

        assertThat(service.list(true, userId, pageable).getContent()).containsExactly(activeRoute);
        assertThat(service.list(false, userId, pageable).getContent()).containsExactly(inactiveRoute);
    }

    @Test
    void listReturnsPagedRoutesForUserWhenNoActiveFilter() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);
        PageRequest pageable = PageRequest.of(1, 10);

        when(repository.findByCreatedBy(userId, pageable))
                .thenReturn(new PageImpl<>(List.of(route), pageable, 21));

        Page<Route> routes = service.list(null, userId, pageable);

        assertThat(routes.getContent()).containsExactly(route);
        assertThat(routes.getNumber()).isEqualTo(1);
        assertThat(routes.getSize()).isEqualTo(10);
        assertThat(routes.getTotalElements()).isEqualTo(21);
    }

    @Test
    void pauseMarksRouteInactive() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(userId);
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));
        when(repository.save(route)).thenReturn(route);

        Route paused = service.pause(routeId, userId);

        assertThat(paused.isActive()).isFalse();
        verify(repository).save(route);
    }

    @Test
    void pauseRejectsRouteOwnedByAnotherUser() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(ownerId);
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));

        assertThatThrownBy(() -> service.pause(routeId, otherUserId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(repository, never()).save(route);
    }

    @Test
    void resumeMarksRouteActive() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(userId);
        route.pause();
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));
        when(repository.save(route)).thenReturn(route);

        Route resumed = service.resume(routeId, userId);

        assertThat(resumed.isActive()).isTrue();
        verify(repository).save(route);
    }

    @Test
    void resumeRejectsRouteOwnedByAnotherUser() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(ownerId);
        route.pause();
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));

        assertThatThrownBy(() -> service.resume(routeId, otherUserId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(repository, never()).save(route);
    }

    @Test
    void deleteRemovesExistingRoute() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID userId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(userId);
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));

        service.delete(routeId, userId);

        verify(alertRules).deleteByRouteId(routeId);
        verify(repository).deleteById(routeId);
        verify(repository).flush();
        verify(latestPriceCache).evict(routeId);
    }

    @Test
    void deleteRejectsRouteOwnedByAnotherUser() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.setCreatedBy(ownerId);
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));

        assertThatThrownBy(() -> service.delete(routeId, otherUserId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        verify(alertRules, never()).deleteByRouteId(routeId);
        verify(repository, never()).deleteById(routeId);
        verify(latestPriceCache, never()).evict(routeId);
    }

    @Test
    void pauseThrowsWhenRouteDoesNotExist() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID routeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.pause(routeId, userId))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Route not found");
        verify(latestPriceCache, never()).evict(routeId);
    }

    private void stubDuplicateLookup(RouteRepository repository) {
        when(repository.findByOriginAndDestinationAndCabinClassAndCurrencyAndTripTypeAndDepartureDateFromAndDepartureDateToAndReturnDateFromAndReturnDateToAndMinStayDaysAndMaxStayDaysAndMaxTransfersAndCreatedBy(
                anyString(), anyString(), anyString(), anyString(), any(), any(), any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(Optional.empty());
    }
}
