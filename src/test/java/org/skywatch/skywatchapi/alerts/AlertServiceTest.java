package org.skywatch.skywatchapi.alerts;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.dto.CreateAlertRequest;
import org.skywatch.skywatchapi.routes.RouteService;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class AlertServiceTest {

    @Test
    void createChecksOwnershipNormalizesCurrencyAndAppliesDefaultCooldown() {
        AlertRuleRepository repository = mock(AlertRuleRepository.class);
        RouteService routeService = mock(RouteService.class);
        AlertService service = new AlertService(repository, routeService);
        UUID routeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AlertRule saved = AlertRule.create(routeId, new BigDecimal("300.00"), "USD", 60);

        when(repository.save(any())).thenReturn(saved);

        AlertRule response = service.create(
                routeId,
                new CreateAlertRequest(new BigDecimal("300.00"), "usd", null),
                userId
        );

        assertThat(response).isSameAs(saved);
        verify(routeService).getOwnedRoute(routeId, userId);
        verify(repository).save(argThat(alert ->
                routeId.equals(alert.getRouteId())
                        && new BigDecimal("300.00").compareTo(alert.getTargetPrice()) == 0
                        && "USD".equals(alert.getCurrency())
                        && alert.getCooldownMinutes() == 60
        ));
    }

    @Test
    void listChecksOwnershipBeforeReadingAlerts() {
        AlertRuleRepository repository = mock(AlertRuleRepository.class);
        RouteService routeService = mock(RouteService.class);
        AlertService service = new AlertService(repository, routeService);
        UUID routeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AlertRule alert = AlertRule.create(routeId, new BigDecimal("300.00"), "USD", 15);

        when(repository.findByRouteIdAndActiveTrue(routeId)).thenReturn(List.of(alert));

        List<AlertRule> response = service.list(routeId, userId);

        assertThat(response).containsExactly(alert);
        verify(routeService).getOwnedRoute(routeId, userId);
    }
}
