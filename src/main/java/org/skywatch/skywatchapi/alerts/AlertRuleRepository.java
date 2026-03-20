package org.skywatch.skywatchapi.alerts;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface AlertRuleRepository extends JpaRepository<AlertRule, UUID> {
    List<AlertRule> findByRouteIdAndActiveTrue(UUID routeId);

    long deleteByRouteId(UUID routeId);
}

// alert_rules table has two different types of ids
// id the primary key which is unique to every single row
// route_id which is the foeign key
