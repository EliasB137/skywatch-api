package org.skywatch.skywatchapi.routes;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.AlertRuleRepository;
import org.skywatch.skywatchapi.pricing.cache.LatestPriceCache;
import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;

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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RouteServiceTest {

    @Test
    void createUsesExplicitDepartureMonthWhenProvided() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                null,
                "2026-04",
                null, null,
                null, null,
                null, null,
                null
        ));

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
    }

    @Test
    void createDefaultsDepartureMonthFromConfiguredOffsetWhenMissing() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 2);

        Route route = service.create(new CreateRouteRequest(
                "jfk", "lon", "economy", "usd",
                null,
                null,
                null, null,
                null, null,
                null, null,
                null
        ));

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
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                RouteTripType.ONE_WAY,
                "2026-05",
                LocalDate.of(2026, 5, 10),
                LocalDate.of(2026, 5, 20),
                null, null,
                null, null,
                1
        ));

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
        stubDuplicateLookup(repository);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                RouteTripType.ROUND_TRIP,
                "2026-03",
                LocalDate.of(2026, 3, 10),
                LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 3, 14),
                LocalDate.of(2026, 3, 17),
                3,
                3,
                1
        ));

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
        stubDuplicateLookup(repository);
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        assertThatThrownBy(() -> service.create(new CreateRouteRequest(
                "tlv", "par", "economy", "usd",
                RouteTripType.ROUND_TRIP,
                "2026-03",
                LocalDate.of(2026, 3, 10),
                LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 3, 14),
                LocalDate.of(2026, 3, 17),
                9,
                9,
                1
        ))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("do not overlap");
    }

    @Test
    void listReturnsOnlyRoutesMatchingActiveFilter() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        Route activeRoute = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        Route inactiveRoute = Route.create("JFK", "LON", "ECONOMY", "USD", YearMonth.of(2026, 6));
        inactiveRoute.pause();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findByActive(true)).thenReturn(List.of(activeRoute));
        when(repository.findByActive(false)).thenReturn(List.of(inactiveRoute));

        assertThat(service.list(true)).containsExactly(activeRoute);
        assertThat(service.list(false)).containsExactly(inactiveRoute);
    }

    @Test
    void pauseMarksRouteInactive() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));
        when(repository.save(route)).thenReturn(route);

        Route paused = service.pause(routeId);

        assertThat(paused.isActive()).isFalse();
        verify(repository).save(route);
    }

    @Test
    void resumeMarksRouteActive() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        route.pause();
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));
        when(repository.save(route)).thenReturn(route);

        Route resumed = service.resume(routeId);

        assertThat(resumed.isActive()).isTrue();
        verify(repository).save(route);
    }

    @Test
    void deleteRemovesExistingRoute() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        Route route = Route.create("TLV", "PAR", "ECONOMY", "USD", YearMonth.of(2026, 5));
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.of(route));

        service.delete(routeId);

        verify(alertRules).deleteByRouteId(routeId);
        verify(repository).deleteById(routeId);
        verify(repository).flush();
        verify(latestPriceCache).evict(routeId);
    }

    @Test
    void pauseThrowsWhenRouteDoesNotExist() {
        RouteRepository repository = mock(RouteRepository.class);
        AlertRuleRepository alertRules = mock(AlertRuleRepository.class);
        LatestPriceCache latestPriceCache = mock(LatestPriceCache.class);
        UUID routeId = UUID.randomUUID();
        RouteService service = new RouteService(repository, alertRules, latestPriceCache, 1);

        when(repository.findById(routeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.pause(routeId))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Route not found");
        verify(latestPriceCache, never()).evict(routeId);
    }

    private void stubDuplicateLookup(RouteRepository repository) {
        when(repository.findByOriginAndDestinationAndCabinClassAndCurrencyAndTripTypeAndDepartureDateFromAndDepartureDateToAndReturnDateFromAndReturnDateToAndMinStayDaysAndMaxStayDaysAndMaxTransfers(
                anyString(), anyString(), anyString(), anyString(), any(), any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(Optional.empty());
    }
}
