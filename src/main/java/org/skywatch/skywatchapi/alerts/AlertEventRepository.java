package org.skywatch.skywatchapi.alerts;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface AlertEventRepository extends JpaRepository<AlertEvent, Long> {
    Optional<AlertEvent> findByRuleIdAndSnapshotId(UUID ruleId, Long snapshotId);
}
