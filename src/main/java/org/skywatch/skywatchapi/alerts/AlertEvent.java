package org.skywatch.skywatchapi.alerts;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "alert_events",
        uniqueConstraints = @UniqueConstraint(name = "uq_rule_snapshot", columnNames = {"rule_id", "snapshot_id"}))
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AlertEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "rule_id", nullable = false)
    private UUID ruleId;

    @Column(name = "snapshot_id", nullable = false)
    private Long snapshotId;

    @Column(name = "triggered_at", nullable = false)
    private Instant triggeredAt;

    @Column(nullable = false)
    private boolean delivered = false;


    public static AlertEvent of(UUID ruleId, Long snapshotId) {
        AlertEvent e = new AlertEvent();
        e.ruleId = ruleId;
        e.snapshotId = snapshotId;
        e.triggeredAt = Instant.now();
        e.delivered = false;
        return e;
    }

}
