package com.restspotfinder.domain.route.repository;

import com.restspotfinder.domain.route.entity.Route;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface RouteRepository extends JpaRepository<Route, Long> {
    List<Route> findBySearchId(long searchId);

    /** 기준 시각보다 먼저 만들어진 경로를 지우고 지운 건수를 돌려준다 */
    @Modifying
    @Query("DELETE FROM Route r WHERE r.createdDate < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") LocalDateTime cutoff);
}
