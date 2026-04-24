package org.skywatch.skywatchapi.alerts.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateAlertRequest(
        @NotNull @Positive BigDecimal targetPrice,
        @NotBlank @Size(min = 3, max = 3) String currency,
        @Positive Integer cooldownMinutes
) {}
