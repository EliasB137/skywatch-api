package org.skywatch.skywatchapi.alerts.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AlertResponse(
        UUID id,
        UUID routeId,
        boolean active,
        BigDecimal targetPrice,
        String currency,
        int cooldownMinutes,
        Instant lastTriggeredAt,
        Instant createdAt
) {}
