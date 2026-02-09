package org.skywatch.skywatchapi.pricing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PriceSnapshotRepository extends JpaRepository<PriceSnapshot, Long> {

    @Query("select s from PriceSnapshot s where s.routeId = :routeId order by s.observedAt desc")
    List<PriceSnapshot> findLatestForRoute(UUID routeId);

    @Query("select s from PriceSnapshot s where s.routeId = :routeId order by s.observedAt desc")
    List<PriceSnapshot> findHistory(UUID routeId, org.springframework.data.domain.Pageable pageable);

    @Query("select s from PriceSnapshot s where s.routeId = :routeId order by s.observedAt desc")
    Optional<PriceSnapshot> findTopByRouteIdOrderByObservedAtDesc(UUID routeId);
}

//here we used the query annotation instead of the long funciotn names because here the queries are harder than before
// and would require really long function names

// pageable allows the user to say give me the first 20 results page 0 then give me the next 20 page 1 ...