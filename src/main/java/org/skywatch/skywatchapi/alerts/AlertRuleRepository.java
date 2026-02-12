package org.skywatch.skywatchapi.alerts;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface AlertRuleRepository extends JpaRepository<AlertRule, UUID> {
    List<AlertRule> findByRouteIdAndActiveTrue(UUID routeId);
}
