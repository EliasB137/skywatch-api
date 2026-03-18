package org.skywatch.skywatchapi.routes;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.routes.dto.CreateRouteRequest;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RouteServiceTest {

    @Test
    void createUsesExplicitDepartureMonthWhenProvided() {
        RouteRepository repository = mock(RouteRepository.class);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, 1);

        Route route = service.create(new CreateRouteRequest("tlv", "par", "economy", "usd", "2026-04", null, null, null));

        assertThat(route.getOrigin()).isEqualTo("TLV");
        assertThat(route.getDestination()).isEqualTo("PAR");
        assertThat(route.getCabinClass()).isEqualTo("ECONOMY");
        assertThat(route.getCurrency()).isEqualTo("USD");
        assertThat(route.getDepartureMonth()).isEqualTo(YearMonth.of(2026, 4));
        assertThat(route.getDepartureDateFrom()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(route.getDepartureDateTo()).isEqualTo(LocalDate.of(2026, 4, 30));
        assertThat(route.getMaxTransfers()).isNull();
    }

    @Test
    void createDefaultsDepartureMonthFromConfiguredOffsetWhenMissing() {
        RouteRepository repository = mock(RouteRepository.class);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, 2);

        Route route = service.create(new CreateRouteRequest("jfk", "lon", "economy", "usd", null, null, null, null));

        YearMonth expectedMonth = YearMonth.now(ZoneOffset.UTC).plusMonths(2);
        assertThat(route.getDepartureMonth()).isEqualTo(expectedMonth);
        assertThat(route.getDepartureDateFrom()).isEqualTo(expectedMonth.atDay(1));
        assertThat(route.getDepartureDateTo()).isEqualTo(expectedMonth.atEndOfMonth());
    }

    @Test
    void createUsesExplicitTripWindowAndTransferCap() {
        RouteRepository repository = mock(RouteRepository.class);
        when(repository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));
        RouteService service = new RouteService(repository, 1);

        Route route = service.create(new CreateRouteRequest(
                "tlv",
                "par",
                "economy",
                "usd",
                "2026-05",
                LocalDate.of(2026, 5, 10),
                LocalDate.of(2026, 5, 20),
                1
        ));

        assertThat(route.getDepartureMonth()).isEqualTo(YearMonth.of(2026, 5));
        assertThat(route.getDepartureDateFrom()).isEqualTo(LocalDate.of(2026, 5, 10));
        assertThat(route.getDepartureDateTo()).isEqualTo(LocalDate.of(2026, 5, 20));
        assertThat(route.getMaxTransfers()).isEqualTo(1);
    }
}
