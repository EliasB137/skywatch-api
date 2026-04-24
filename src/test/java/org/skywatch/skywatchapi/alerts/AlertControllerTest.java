package org.skywatch.skywatchapi.alerts;

import org.junit.jupiter.api.Test;
import org.skywatch.skywatchapi.alerts.dto.AlertResponse;
import org.skywatch.skywatchapi.alerts.dto.CreateAlertRequest;
import org.skywatch.skywatchapi.users.User;
import org.skywatch.skywatchapi.users.UserService;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AlertControllerTest {

    private static final String API_KEY = "test-api-key";

    @Test
    void createResolvesUserAndReturnsAlertResponse() {
        AlertService alertService = mock(AlertService.class);
        UserService userService = mock(UserService.class);
        AlertController controller = new AlertController(alertService, userService);
        UUID routeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AlertRule saved = AlertRule.create(routeId, new BigDecimal("300.00"), "USD", 15);

        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        when(alertService.create(eq(routeId), any(), eq(userId))).thenReturn(saved);

        AlertResponse response = controller.create(
                routeId,
                new CreateAlertRequest(new BigDecimal("300.00"), "USD", 15),
                API_KEY
        );

        assertThat(response.routeId()).isEqualTo(routeId);
        assertThat(response.targetPrice()).isEqualByComparingTo("300.00");
        assertThat(response.currency()).isEqualTo("USD");
        assertThat(response.cooldownMinutes()).isEqualTo(15);
        verify(alertService).create(eq(routeId), any(CreateAlertRequest.class), eq(userId));
    }

    @Test
    void listResolvesUserAndReturnsAlertResponses() {
        AlertService alertService = mock(AlertService.class);
        UserService userService = mock(UserService.class);
        AlertController controller = new AlertController(alertService, userService);
        UUID routeId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AlertRule alert = AlertRule.create(routeId, new BigDecimal("300.00"), "USD", 15);

        when(userService.resolveUser(API_KEY)).thenReturn(userWithId(userId));
        when(alertService.list(routeId, userId)).thenReturn(java.util.List.of(alert));

        java.util.List<AlertResponse> response = controller.list(routeId, API_KEY);

        assertThat(response).singleElement()
                .extracting("routeId", "currency", "cooldownMinutes")
                .containsExactly(routeId, "USD", 15);
        verify(alertService).list(routeId, userId);
    }

    private User userWithId(UUID id) {
        User user = User.create("test-hash");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
