package org.skywatch.skywatchapi.pricing;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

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

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw", columnDefinition = "jsonb")
    private String raw;

    @Column(nullable = false, length = 3)
    private String currency;


    public static PriceSnapshot of(
            java.util.UUID routeId,
            String provider,
            BigDecimal priceAmount,
            String currency,
            Instant observedAt,
            String raw
    ) {
        PriceSnapshot s = new PriceSnapshot();
        s.routeId = routeId;
        s.provider = provider;
        s.priceAmount = priceAmount;
        s.currency = currency;
        s.observedAt = observedAt;
        s.raw = raw;
        return s;
    }


}

// not mapping many to one just yet in order to avoid pitfalls
// json vs jsonb json stares data as exact text which is slow to search jsonb stores it in a birnary format wich is super fast to search and index
//// the java code treats raw like a string not as a jsonb
//@jdbctypecode tells spring boot that this is json data