package org.skywatch.skywatchapi.pricing;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name ="price_snapshots",
        indexes = {@Index(name="idx_price_snapshots_route_obeserved",columnList="route_id,obeserved_at")})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PriceSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="route_id",nullable=false)
    private java.util.UUID routeId;

    @Column(nullable = false)
    private String provider;

    @Column(name = "price_amount",nullable = false, precision=12 ,scale=2)
    private BigDecimal priceAmount;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    @Column(columnDefinition = "jsonb")
    private String raw;

    public static PriceSnapshot of(java.util.UUID routeId, String provider, BigDecimal priceAmount, Instant observedAt, String raw) {
        PriceSnapshot r = new PriceSnapshot();
        r.routeId = routeId;
        r.provider = provider;
        r.priceAmount = priceAmount;
        r.observedAt = observedAt;
        r.raw = raw;
        return r;
    }

}

// not mapping many to one just yet in order to avoid pitfalls
